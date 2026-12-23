package com.example.data.repository

import com.example.data.engine.AndroidStreamingAudioRecorder
import com.example.data.engine.LocalQuranWordTracker
import com.example.data.engine.StreamingRecorderState
import com.example.data.engine.WhisperModelManager
import com.example.data.engine.WhisperModelState
import com.example.data.engine.WhisperOnnxEngine
import com.example.data.engine.WordAssessmentMerger
import com.example.data.local.TurkishSurahMetadata
import com.example.domain.engine.AITeacherConversationEngine
import com.example.domain.engine.ReferenceRecitationProvider
import com.example.domain.engine.TeacherGuidanceRequest
import com.example.domain.engine.TeacherStreamEvent
import com.example.domain.model.AlignedQuranWord
import com.example.domain.model.AudioSegment
import com.example.domain.model.Ayah
import com.example.domain.model.DataResult
import com.example.domain.model.FindingCategory
import com.example.domain.model.LiveRecitationSessionSnapshot
import com.example.domain.model.PracticeType
import com.example.domain.model.RecitationCaptureMode
import com.example.domain.model.RecitationFinding
import com.example.domain.model.RecitationReference
import com.example.domain.model.RecitationSessionState
import com.example.domain.model.TeacherChatMessage
import com.example.domain.model.TeacherMessageRole
import com.example.domain.model.WordAlignmentStatus
import com.example.domain.repository.LearningProgressRepository
import com.example.domain.repository.LiveRecitationRepository
import com.example.domain.repository.QuranRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * 100% offline, zero-cloud Live Quran Teacher repository powered by
 * Whisper Base Kur'an (ONNX INT8 seq2seq, Apache-2.0, ~106 MB).
 * - Direct AudioRecord 16 kHz mono PCM16 capture + smooth DSP preprocessing.
 * - Clean standard Whisper prompt ([<|startoftranscript|>, <|ar|>, <|transcribe|>, <|notimestamps|>])
 *   with no-speech silence filtering to avoid mid-utterance prompt misalignment/hallucination.
 * - Strict makharij phonetic & harakat alignment via LocalQuranWordTracker.
 */
class LiveRecitationRepositoryImpl(
    private val quranRepository: QuranRepository,
    private val learningProgressRepository: LearningProgressRepository,
    private val audioRecorder: AndroidStreamingAudioRecorder,
    private val whisperModelManager: WhisperModelManager,
    private val whisperOnnxEngine: WhisperOnnxEngine,
    private val referenceRecitationProvider: ReferenceRecitationProvider,
    private val guidanceEngine: AITeacherConversationEngine,
    private val wordTracker: LocalQuranWordTracker = LocalQuranWordTracker()
) : LiveRecitationRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _session = MutableStateFlow(
        LiveRecitationSessionSnapshot(
            connectionStatusTr = "Hazır • Whisper Base Kur’an (Çevrimdışı)",
            analyzedByModelName = WhisperModelManager.MODEL_DISPLAY_NAME_TR
        )
    )
    override val session: StateFlow<LiveRecitationSessionSnapshot> = _session.asStateFlow()
    override val whisperModelState: StateFlow<WhisperModelState> = whisperModelManager.state

    private var telemetryJob: Job? = null
    private var recorderStateJob: Job? = null
    private var partialSnapshotJob: Job? = null
    private var finalSegmentJob: Job? = null
    private var surahsObserverJob: Job? = null
    private var cachedSurahsObserverJob: Job? = null
    private var startJob: Job? = null
    private var guidanceJob: Job? = null
    private var partialInferenceJob: Job? = null
    private var pendingFinalizeAfterSegment = false

    init {
        observeRecorderAndAudioStreams()
        observeSurahCatalog()
        observeModelState()
    }

    override fun downloadWhisperModel() {
        clearError()
        whisperModelManager.downloadModel()
    }

    override fun cancelWhisperModelDownload() {
        whisperModelManager.cancelDownload()
    }

    override fun deleteWhisperModel() {
        stopSession(logPracticeIfEligible = false)
        whisperModelManager.deleteModel()
        updateModelStatusSnapshot()
    }

    override fun refreshWhisperModelStatus() {
        whisperModelManager.refreshStatus()
        updateModelStatusSnapshot()
    }

    private fun updateModelStatusSnapshot() {
        val status = when (val state = whisperModelManager.state.value) {
            is WhisperModelState.Downloading -> {
                val pct = (state.progressFraction * 100).toInt()
                "Whisper İndiriliyor (%$pct) • ${state.currentFileLabelTr}"
            }
            is WhisperModelState.Ready ->
                "Hazır • Whisper Base Kur’an (Çevrimdışı)"
            WhisperModelState.Checking ->
                "Sinir ağı modeli kontrol ediliyor..."
            is WhisperModelState.Error ->
                "Model Hatası • Tekrar deneyin"
            is WhisperModelState.NotDownloaded ->
                "Kurulum Gerekli • Whisper Kur’an Modelini İndirin"
        }
        _session.update { snap ->
            snap.copy(
                connectionStatusTr = if (snap.sessionState == RecitationSessionState.Idle) status else snap.connectionStatusTr
            )
        }
    }

    private fun observeModelState() {
        scope.launch {
            whisperModelManager.state.collect {
                updateModelStatusSnapshot()
            }
        }
    }

    private fun observeSurahCatalog() {
        surahsObserverJob = scope.launch {
            quranRepository.observeSurahs().collect { list ->
                _session.update { it.copy(availableSurahs = list) }
            }
        }
        cachedSurahsObserverJob = scope.launch {
            quranRepository.observeCachedSurahNumbers().collect { cached ->
                _session.update { it.copy(cachedSurahNumbers = cached) }
            }
        }
    }

    private fun observeRecorderAndAudioStreams() {
        telemetryJob = scope.launch {
            audioRecorder.telemetry.collect { telemetry ->
                if (_session.value.sessionState.isActiveCapture) {
                    _session.update {
                        it.copy(
                            decibels = telemetry.decibels,
                            telemetryLevels = telemetry.recentLevels,
                            elapsedSeconds = telemetry.elapsedSeconds
                        )
                    }
                }
            }
        }

        recorderStateJob = scope.launch {
            audioRecorder.state.collect { recState ->
                when (recState) {
                    is StreamingRecorderState.Error -> {
                        _session.update {
                            it.copy(
                                sessionState = RecitationSessionState.Error(recState.messageTr),
                                lastErrorMessageTr = recState.messageTr,
                                connectionStatusTr = "Mikrofon Hatası"
                            )
                        }
                    }
                    StreamingRecorderState.Recording -> {
                        _session.update {
                            it.copy(
                                sessionState = RecitationSessionState.Listening,
                                connectionStatusTr = "Dinliyor • Whisper Base Kur’an (Çevrimdışı)"
                            )
                        }
                    }
                    StreamingRecorderState.Paused -> {
                        _session.update {
                            it.copy(
                                sessionState = RecitationSessionState.Paused,
                                connectionStatusTr = "Duraklatıldı • Mikrofon Kapalı"
                            )
                        }
                    }
                    StreamingRecorderState.Idle -> Unit
                }
            }
        }

        // Non-destructive rolling snapshots while reciting (single-flight worker)
        partialSnapshotJob = scope.launch {
            audioRecorder.partialSnapshots.collect { snapshot ->
                if (!_session.value.sessionState.isActiveCapture) return@collect
                if (partialInferenceJob?.isActive == true) return@collect
                partialInferenceJob = launch {
                    processAudioSegment(segment = snapshot, isFinal = false)
                }
            }
        }

        // Clean full-utterance segments cut at natural waqf pauses or explicit Ayah submit
        finalSegmentJob = scope.launch {
            audioRecorder.segments.collect { segment ->
                partialInferenceJob?.cancel()
                partialInferenceJob = null
                _session.update { it.copy(pendingQueueCount = it.pendingQueueCount + 1) }
                try {
                    processAudioSegment(segment = segment, isFinal = true)
                } finally {
                    _session.update { it.copy(pendingQueueCount = (it.pendingQueueCount - 1).coerceAtLeast(0)) }
                }
                if (pendingFinalizeAfterSegment) {
                    pendingFinalizeAfterSegment = false
                    finalizeRangeRecitation(_session.value.lastScorePercent)
                }
            }
        }
    }

    private suspend fun processAudioSegment(segment: AudioSegment, isFinal: Boolean) {
        val snap = _session.value
        if (snap.alignedWords.isEmpty()) return
        if (segment.isLikelyNoise && !isFinal) return
        if (whisperModelManager.getModelFiles() == null) return

        if (isFinal) {
            _session.update {
                it.copy(
                    sessionState = RecitationSessionState.AnalyzingSegment,
                    connectionStatusTr = "Whisper Base Kur’an ayeti analiz ediyor..."
                )
            }
        }

        // Always decode with the clean standard Arabic Whisper prompt so partial re-decodes
        // of the same utterance buffer never inject already-heard words as <|startofprev|>.
        val result = whisperOnnxEngine.transcribePcm16(
            pcmBytes = segment.pcm16kMonoBytes,
            maxNewTokens = if (isFinal) 112 else 72,
            previousContextArabic = null
        )

        result.onSuccess { whisperRes ->
            val arabic = whisperRes.textArabic.trim()
            if (arabic.isBlank()) {
                if (isFinal && _session.value.sessionState == RecitationSessionState.AnalyzingSegment && !pendingFinalizeAfterSegment) {
                    _session.update {
                        it.copy(
                            sessionState = RecitationSessionState.Listening,
                            connectionStatusTr = "Dinliyor • Ses algılanmadı, okuyabilirsiniz"
                        )
                    }
                }
                return@onSuccess
            }

            // Rolling partial snapshots and final segment share the exact same utteranceId
            val utteranceId = segment.segmentIndex + 1

            val update = wordTracker.processTranscript(
                utteranceId = utteranceId,
                transcriptArabic = arabic,
                isFinal = isFinal,
                words = _session.value.alignedWords,
                timestampSeconds = _session.value.elapsedSeconds,
                sourceLabelOverrideTr = WhisperModelManager.MODEL_DISPLAY_NAME_TR
            )

            val currentSnap = _session.value
            val nextAyahIdx = currentSnap.selectedAyahs
                .indexOfFirst { it.numberInSurah == update.currentAyahNumber }
                .takeIf { it >= 0 } ?: currentSnap.currentAyahIndex

            val shouldAutoFinish = isFinal && (update.completedRange ||
                (currentSnap.captureMode == RecitationCaptureMode.AYAH_BY_AYAH &&
                    currentSnap.currentAyah?.numberInSurah != update.currentAyahNumber &&
                    update.newlyRecognizedCount > 0))

            _session.update { cur ->
                val combinedFindings = if (update.newFindings.isNotEmpty()) {
                    (update.newFindings + cur.findings).take(50)
                } else {
                    cur.findings
                }
                val newState = when {
                    pendingFinalizeAfterSegment || shouldAutoFinish -> cur.sessionState
                    isFinal && cur.sessionState == RecitationSessionState.AnalyzingSegment -> RecitationSessionState.Listening
                    else -> cur.sessionState
                }
                cur.copy(
                    sessionState = newState,
                    alignedWords = update.updatedWords,
                    currentAyahIndex = if (cur.captureMode == RecitationCaptureMode.CONTINUOUS_VAD) nextAyahIdx else cur.currentAyahIndex,
                    currentWordGlobalIndex = update.currentWordGlobalIndex,
                    processedSegmentCount = cur.processedSegmentCount + if (isFinal) 1 else 0,
                    findings = combinedFindings,
                    lastHeardTranscriptArabic = arabic,
                    lastScorePercent = update.scorePercent,
                    lastFailedSegment = null,
                    analyzedByModelName = "Whisper Base Kur’an (${whisperRes.latencyMs} ms)",
                    lastResultWasClear = update.completedRange && combinedFindings.none { it.category.isConfirmedMistake },
                    lastResultSummaryTr = if (update.completedRange) {
                        "Maşallah, seçili ayet aralığı tamamlandı! Doğruluk: %${update.scorePercent ?: 100}"
                    } else cur.lastResultSummaryTr,
                    connectionStatusTr = if (newState == RecitationSessionState.Listening) {
                        "Dinliyor • Whisper Base Kur’an (${whisperRes.latencyMs} ms)"
                    } else cur.connectionStatusTr
                )
            }

            if (shouldAutoFinish) {
                finalizeRangeRecitation(update.scorePercent)
            }
        }.onFailure { err ->
            if (err is CancellationException) throw err
            val msg = formatErrorTr(err)
            if (isFinal) {
                audioRecorder.stop(emitTail = false)
                _session.update {
                    it.copy(
                        sessionState = RecitationSessionState.Error(msg),
                        lastFailedSegment = segment,
                        lastErrorMessageTr = msg,
                        connectionStatusTr = "Analiz Hatası"
                    )
                }
            }
        }
    }

    private fun formatErrorTr(err: Throwable?): String {
        val raw = err?.message.orEmpty()
        return when {
            raw.contains("ORT_NOT_IMPLEMENTED", ignoreCase = true) ||
                raw.contains("Could not find an implementation", ignoreCase = true) ->
                "Model bu cihazdaki ONNX Runtime sürümüyle uyumsuz bir işlem içeriyor. Modeli silip yeniden kurmayı deneyin."
            raw.contains("OutOfMemory", ignoreCase = true) ->
                "Bellek yetersiz kaldı. Diğer uygulamaları kapatıp tekrar deneyin."
            raw.isNotBlank() -> raw
            else -> "Yapay sinir ağı ses analizi sırasında hata oluştu."
        }
    }


    private fun finalizeRangeRecitation(scorePercent: Int?) {
        partialInferenceJob?.cancel()
        audioRecorder.stop(emitTail = false)
        val snap = _session.value
        val activeAyah = snap.currentAyah
        val hasMistakes = snap.mistakeCount > 0
        val celebration = if (!hasMistakes && snap.cautionCount == 0 && activeAyah != null) {
            listOf(
                RecitationFinding(
                    id = "nn_ok_${activeAyah.numberInSurah}_${UUID.randomUUID().toString().take(5)}",
                    timestampSeconds = snap.elapsedSeconds,
                    surahNumber = activeAyah.surahNumber,
                    ayahNumber = activeAyah.numberInSurah,
                    category = FindingCategory.CORRECT_RECITATION,
                    confidenceLabelTr = "Sinir Ağı Doğrulama",
                    titleTr = "${snap.surahNameTr} Okuması Tamamlandı",
                    explanationTr = "Tüm kelimeler Whisper Kur’an sinir ağı modeli tarafından doğrulandı (%${scorePercent ?: 100}).",
                    correctionTipTr = "Harika! Bir sonraki ayete veya sureye geçebilirsiniz.",
                    sourceLabelTr = WhisperModelManager.MODEL_DISPLAY_NAME_TR,
                    isMockData = false
                )
            )
        } else emptyList()

        _session.update { current ->
            current.copy(
                sessionState = RecitationSessionState.Completed,
                decibels = 0f,
                telemetryLevels = List(28) { 0.06f },
                findings = (celebration + current.findings).take(50),
                lastResultWasClear = !hasMistakes && current.cautionCount == 0,
                lastResultSummaryTr = when {
                    !hasMistakes && current.cautionCount == 0 ->
                        "Maşallah, temiz ve doğru okudunuz! (%${scorePercent ?: 100})"
                    !hasMistakes ->
                        "${current.cautionCount} hareke/telaffuz uyarısı var (%${scorePercent ?: 100}). Sarı kelimeleri kontrol edin."
                    else ->
                        "${current.mistakeCount} hata/atlama ve ${current.cautionCount} uyarı bulundu. Kırmızı kelimelere dokunup tekrar deneyebilirsiniz."
                },
                connectionStatusTr = "Tamamlandı • Whisper Base Kur’an"
            )
        }
    }

    override suspend fun refreshAvailableSurahs() {
        _session.update { it.copy(isLoadingSurahs = true) }
        quranRepository.refreshSurahs(force = false)
        _session.update { it.copy(isLoadingSurahs = false) }
    }

    override suspend fun loadSurahRange(
        surahNumber: Int,
        startAyah: Int,
        endAyah: Int?
    ) {
        val safeSurah = surahNumber.coerceIn(1, 114)
        _session.update { it.copy(isLoadingAyahs = true, dataErrorTr = null) }

        var ayahs = quranRepository.observeAyahs(safeSurah).first()
        if (ayahs.isEmpty()) {
            when (val remoteResult = quranRepository.loadSurahAyahs(safeSurah, forceRefresh = false)) {
                is DataResult.Success -> ayahs = remoteResult.data
                is DataResult.Error -> {
                    if (safeSurah == 1) {
                        when (val bundled = quranRepository.importBundledTestDataset()) {
                            is DataResult.Success -> ayahs = quranRepository.observeAyahs(1).first()
                            is DataResult.Error -> {
                                _session.update { it.copy(isLoadingAyahs = false, dataErrorTr = bundled.messageTr) }
                                return
                            }
                        }
                    } else {
                        _session.update { it.copy(isLoadingAyahs = false, dataErrorTr = remoteResult.messageTr) }
                        return
                    }
                }
            }
        }

        if (ayahs.isEmpty()) {
            _session.update {
                it.copy(isLoadingAyahs = false, dataErrorTr = "$safeSurah. sure ayetleri yüklenemedi.")
            }
            return
        }

        val surahNameTr = _session.value.availableSurahs
            .firstOrNull { it.number == safeSurah }
            ?.nameTurkish
            ?: TurkishSurahMetadata.turkishName(safeSurah, "Sure $safeSurah")

        val maxAyah = ayahs.last().numberInSurah
        val safeStart = startAyah.coerceIn(1, maxAyah)
        val requestedEnd = endAyah ?: maxAyah
        val safeEnd = requestedEnd.coerceIn(safeStart, maxAyah)
        val filtered = ayahs.filter { it.numberInSurah in safeStart..safeEnd }
        val aligned = buildAlignedWords(filtered)
        wordTracker.reset(0)

        _session.update {
            it.copy(
                surahNumber = safeSurah,
                surahNameTr = surahNameTr,
                startAyah = safeStart,
                endAyah = safeEnd,
                allAvailableAyahs = ayahs,
                selectedAyahs = filtered,
                alignedWords = aligned,
                currentAyahIndex = 0,
                currentWordGlobalIndex = if (aligned.isNotEmpty()) 0 else -1,
                isLoadingAyahs = false,
                dataErrorTr = null,
                findings = emptyList(),
                processedSegmentCount = 0,
                lastHeardTranscriptArabic = null,
                lastScorePercent = null,
                lastResultSummaryTr = null,
                lastResultWasClear = false,
                lastFailedSegment = null,
                lastErrorMessageTr = null,
                analyzedByModelName = WhisperModelManager.MODEL_DISPLAY_NAME_TR,
                teacherStreamText = "",
                isRepeatingPassage = false,
                repeatingAyahNumber = null
            )
        }
    }

    private fun buildAlignedWords(ayahs: List<Ayah>): List<AlignedQuranWord> {
        var globalIdx = 0
        val list = mutableListOf<AlignedQuranWord>()
        ayahs.forEach { ayah ->
            ayah.wordsArabic.forEachIndexed { idx, word ->
                list.add(
                    AlignedQuranWord(
                        globalIndex = globalIdx,
                        surahNumber = ayah.surahNumber,
                        ayahNumber = ayah.numberInSurah,
                        wordIndexInAyah = idx + 1,
                        textArabicUthmani = word,
                        status = if (globalIdx == 0) WordAlignmentStatus.ACTIVE else WordAlignmentStatus.PENDING
                    )
                )
                globalIdx++
            }
        }
        return list
    }

    override fun setCaptureMode(mode: RecitationCaptureMode) {
        if (_session.value.captureMode == mode) return
        stopSession(logPracticeIfEligible = false)
        _session.update {
            it.copy(
                captureMode = mode,
                sessionState = RecitationSessionState.Idle,
                connectionStatusTr = "Hazır • ${mode.shortLabelTr}"
            )
        }
    }

    override fun startSession() {
        val snap = _session.value
        if (snap.selectedAyahs.isEmpty()) {
            val msg = "Önce çalışılacak sure ve ayet aralığı yüklenmelidir."
            _session.update {
                it.copy(
                    sessionState = RecitationSessionState.Error(msg),
                    lastErrorMessageTr = msg,
                    connectionStatusTr = "Ayet Verisi Eksik"
                )
            }
            return
        }

        if (whisperModelManager.getModelFiles() == null) {
            val msg = "Canlı takip için önce yukarıdaki karttan Whisper Base Kur’an (~106 MB) modelini indirin."
            _session.update {
                it.copy(
                    sessionState = RecitationSessionState.Error(msg),
                    lastErrorMessageTr = msg,
                    connectionStatusTr = "Model Kurulumu Gerekli"
                )
            }
            return
        }

        if (!audioRecorder.hasMicrophonePermission()) {
            val msg = "Mikrofon izni verilmedi. Lütfen mikrofon erişimine izin verin."
            _session.update {
                it.copy(
                    sessionState = RecitationSessionState.Error(msg),
                    lastErrorMessageTr = msg,
                    connectionStatusTr = "Mikrofon İzni Gerekli"
                )
            }
            return
        }

        val activeAyahNumber = snap.currentAyah?.numberInSurah ?: snap.startAyah
        val updatedWords: List<AlignedQuranWord>
        val startGlobalIdx: Int
        if (snap.captureMode == RecitationCaptureMode.AYAH_BY_AYAH || snap.isRepeatingPassage) {
            updatedWords = WordAssessmentMerger.resetAyahWords(snap.alignedWords, activeAyahNumber)
            startGlobalIdx = updatedWords.indexOfFirst { it.ayahNumber == activeAyahNumber }.coerceAtLeast(0)
        } else {
            startGlobalIdx = snap.alignedWords
                .indexOfFirst { it.ayahNumber == activeAyahNumber }
                .coerceAtLeast(0)
            updatedWords = snap.alignedWords.mapIndexed { idx, w ->
                w.copy(
                    status = when {
                        idx == startGlobalIdx -> WordAlignmentStatus.ACTIVE
                        idx < startGlobalIdx -> w.status
                        else -> WordAlignmentStatus.PENDING
                    },
                    heardWordArabic = if (idx >= startGlobalIdx) null else w.heardWordArabic
                )
            }
        }
        wordTracker.reset(startGlobalIdx)
        pendingFinalizeAfterSegment = false

        _session.update {
            it.copy(
                sessionState = RecitationSessionState.Connecting,
                alignedWords = updatedWords,
                currentWordGlobalIndex = startGlobalIdx,
                elapsedSeconds = 0,
                lastErrorMessageTr = null,
                lastFailedSegment = null,
                lastHeardTranscriptArabic = null,
                lastScorePercent = null,
                lastResultSummaryTr = null,
                lastResultWasClear = false,
                analyzedByModelName = WhisperModelManager.MODEL_DISPLAY_NAME_TR,
                teacherStreamText = "",
                connectionStatusTr = "Whisper Base Kur’an belleğe yükleniyor..."
            )
        }

        startJob?.cancel()
        startJob = scope.launch {
            val whisperRes = whisperOnnxEngine.ensureLoaded()
            if (whisperRes.isFailure) {
                val errMsg = formatErrorTr(whisperRes.exceptionOrNull())
                _session.update {
                    it.copy(
                        sessionState = RecitationSessionState.Error(errMsg),
                        lastErrorMessageTr = errMsg,
                        connectionStatusTr = "Model Yükleme Hatası"
                    )
                }
                return@launch
            }

            val started = audioRecorder.start(
                mode = _session.value.captureMode,
                targetAyahNumber = activeAyahNumber
            )
            if (!started) {
                val recErr = (audioRecorder.state.value as? StreamingRecorderState.Error)?.messageTr
                    ?: "Mikrofon başlatılamadı. Başka bir uygulama mikrofonu kullanıyor olabilir."
                _session.update {
                    it.copy(
                        sessionState = RecitationSessionState.Error(recErr),
                        lastErrorMessageTr = recErr,
                        connectionStatusTr = "Mikrofon Hatası"
                    )
                }
            }
        }
    }

    override fun pauseSession() {
        if (!_session.value.sessionState.isActiveCapture) return
        audioRecorder.pause()
        _session.update {
            it.copy(
                sessionState = RecitationSessionState.Paused,
                connectionStatusTr = "Duraklatıldı • Mikrofon Kapalı"
            )
        }
    }

    override fun resumeSession() {
        if (_session.value.sessionState != RecitationSessionState.Paused) return
        audioRecorder.resume()
    }

    override fun submitAyahRecording() {
        val snap = _session.value
        val targetAyah = snap.currentAyah?.numberInSurah ?: snap.startAyah
        pendingFinalizeAfterSegment = true
        _session.update {
            it.copy(
                sessionState = RecitationSessionState.AnalyzingSegment,
                connectionStatusTr = "Son kayıt sinir ağı ile değerlendiriliyor..."
            )
        }
        scope.launch {
            audioRecorder.finishAndEmit(targetAyahNumber = targetAyah)
        }
    }

    override fun retryLastFailedSegment() {
        val failed = _session.value.lastFailedSegment
        clearError()
        if (failed != null) {
            scope.launch {
                processAudioSegment(failed, isFinal = true)
            }
        } else {
            startSession()
        }
    }

    override fun stopSession(logPracticeIfEligible: Boolean) {
        val stateSnapshot = _session.value
        val elapsed = stateSnapshot.elapsedSeconds
        pendingFinalizeAfterSegment = false
        startJob?.cancel()
        partialInferenceJob?.cancel()
        audioRecorder.stop(emitTail = false)

        _session.update {
            it.copy(
                sessionState = if (it.processedSegmentCount > 0 || elapsed >= 3) {
                    RecitationSessionState.Completed
                } else {
                    RecitationSessionState.Idle
                },
                decibels = 0f,
                telemetryLevels = List(28) { 0.06f },
                isTeacherResponding = false,
                connectionStatusTr = "Oturum Durduruldu • Mikrofon Kapalı"
            )
        }

        if (logPracticeIfEligible && elapsed >= 5) {
            val mins = ((elapsed + 59) / 60).coerceAtLeast(1)
            scope.launch(Dispatchers.IO) {
                learningProgressRepository.logPracticeSession(
                    type = PracticeType.LIVE_MONITOR,
                    surahNumber = stateSnapshot.surahNumber,
                    surahNameTurkish = stateSnapshot.surahNameTr,
                    ayahRange = "${stateSnapshot.startAyah}-${stateSnapshot.endAyah}",
                    durationMinutes = mins,
                    notesTr = "Whisper Kur’an Sinir Ağı oturumu (${elapsed} sn, %${stateSnapshot.lastScorePercent ?: 0})"
                )
            }
        }
    }

    override fun selectAyahInRange(ayahNumber: Int) {
        _session.update { snap ->
            val idx = snap.selectedAyahs.indexOfFirst { it.numberInSurah == ayahNumber }
            if (idx < 0) return@update snap
            val firstWordIdx = snap.alignedWords.indexOfFirst { it.ayahNumber == ayahNumber }
            if (firstWordIdx >= 0) {
                wordTracker.jumpToWord(firstWordIdx)
            }
            audioRecorder.updateTargetAyah(ayahNumber)
            snap.copy(
                currentAyahIndex = idx,
                currentWordGlobalIndex = if (firstWordIdx >= 0) firstWordIdx else snap.currentWordGlobalIndex
            )
        }
    }

    override fun startRepeatAyah(ayahNumber: Int) {
        selectAyahInRange(ayahNumber)
        _session.update { snap ->
            val updatedWords = WordAssessmentMerger.resetAyahWords(snap.alignedWords, ayahNumber)
            val firstIdx = updatedWords.indexOfFirst { it.ayahNumber == ayahNumber }.coerceAtLeast(0)
            wordTracker.reset(firstIdx)
            snap.copy(
                alignedWords = updatedWords,
                currentWordGlobalIndex = firstIdx,
                isRepeatingPassage = true,
                repeatingAyahNumber = ayahNumber,
                lastHeardTranscriptArabic = null,
                lastScorePercent = null,
                lastResultSummaryTr = null,
                lastResultWasClear = false
            )
        }
    }

    override fun stopRepeatMode() {
        _session.update { it.copy(isRepeatingPassage = false, repeatingAyahNumber = null) }
    }

    override fun requestTeacherGuidance(questionTr: String?, finding: RecitationFinding?) {
        val snap = _session.value
        guidanceJob?.cancel()

        if (!questionTr.isNullOrBlank()) {
            val learnerMsg = TeacherChatMessage(
                id = "u_${UUID.randomUUID().toString().take(6)}",
                role = TeacherMessageRole.LEARNER,
                textTr = questionTr,
                timestampSeconds = snap.elapsedSeconds,
                isMockData = false
            )
            _session.update { it.copy(teacherMessages = (it.teacherMessages + learnerMsg).takeLast(16)) }
        }

        guidanceJob = scope.launch {
            try {
                guidanceEngine.generateGuidance(
                    TeacherGuidanceRequest(
                        surahNameTr = snap.surahNameTr,
                        activeAyah = snap.currentAyah,
                        learnerQuestionTr = questionTr,
                        focusedFinding = finding,
                        conversationHistory = snap.teacherMessages
                    )
                ).collect { event ->
                    when (event) {
                        TeacherStreamEvent.Started -> {
                            _session.update { it.copy(isTeacherResponding = true, teacherStreamText = "") }
                        }
                        is TeacherStreamEvent.Chunk -> {
                            _session.update { it.copy(isTeacherResponding = true, teacherStreamText = event.accumulatedTextTr) }
                        }
                        is TeacherStreamEvent.Completed -> {
                            val teacherMsg = TeacherChatMessage(
                                id = "t_${UUID.randomUUID().toString().take(6)}",
                                role = TeacherMessageRole.TEACHER,
                                textTr = event.fullTextTr,
                                timestampSeconds = _session.value.elapsedSeconds,
                                isMockData = false
                            )
                            _session.update {
                                it.copy(
                                    isTeacherResponding = false,
                                    teacherStreamText = event.fullTextTr,
                                    analyzedByModelName = event.modelNameUsed ?: guidanceEngine.engineNameTr,
                                    teacherMessages = (it.teacherMessages + teacherMsg).takeLast(16)
                                )
                            }
                        }
                        is TeacherStreamEvent.Error -> {
                            _session.update {
                                it.copy(
                                    isTeacherResponding = false,
                                    lastErrorMessageTr = event.messageTr
                                )
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            }
        }
    }

    override suspend fun resolveReferenceAudio(surahNumber: Int, ayahNumber: Int): RecitationReference? {
        return referenceRecitationProvider.getReferenceForAyah(surahNumber, ayahNumber)
    }

    override fun clearError() {
        audioRecorder.resetError()
        _session.update { snap ->
            if (snap.sessionState is RecitationSessionState.Error) {
                snap.copy(
                    sessionState = RecitationSessionState.Idle,
                    lastErrorMessageTr = null,
                    connectionStatusTr = "Hazır • Whisper Base Kur’an (Çevrimdışı)"
                )
            } else {
                snap.copy(dataErrorTr = null, lastErrorMessageTr = null)
            }
        }
    }

    override fun release() {
        stopSession(logPracticeIfEligible = false)
        telemetryJob?.cancel()
        recorderStateJob?.cancel()
        partialSnapshotJob?.cancel()
        finalSegmentJob?.cancel()
        surahsObserverJob?.cancel()
        cachedSurahsObserverJob?.cancel()
        startJob?.cancel()
        partialInferenceJob?.cancel()
        guidanceJob?.cancel()
        whisperOnnxEngine.release()
    }
}
