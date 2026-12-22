package com.example.data.repository

import com.example.data.engine.AndroidStreamingAudioRecorder
import com.example.data.engine.FastConformerModelManager
import com.example.data.engine.FastConformerModelState
import com.example.data.engine.FastConformerOnnxEngine
import com.example.data.engine.LocalQuranWordTracker
import com.example.data.engine.RecitationRefereeEngine
import com.example.data.engine.RefereeDecision
import com.example.data.engine.RefereeVerdict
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
import com.example.domain.model.ActiveEngineMode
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
 * 100% offline, zero-cloud Live Quran Teacher repository powered by a Cascade Ensemble ("Hakem Sistemi"):
 * - Primary fast acoustic tracker: Tilawi FastConformer (ONNX CTC, CC-BY-4.0, ~88 MB)
 * - Secondary verification referee: Whisper Base Kur'an (ONNX INT8 seq2seq, Apache-2.0, ~106 MB)
 * - Supports Dual Referee Mode (both ready), FastConformer-Only, or Whisper-Only seamlessly.
 * - Direct AudioRecord 16 kHz mono PCM16 capture + DSP preprocessing + Makharij phonetic matcher.
 */
class LiveRecitationRepositoryImpl(
    private val quranRepository: QuranRepository,
    private val learningProgressRepository: LearningProgressRepository,
    private val audioRecorder: AndroidStreamingAudioRecorder,
    private val whisperModelManager: WhisperModelManager,
    private val whisperOnnxEngine: WhisperOnnxEngine,
    private val referenceRecitationProvider: ReferenceRecitationProvider,
    private val guidanceEngine: AITeacherConversationEngine,
    private val wordTracker: LocalQuranWordTracker = LocalQuranWordTracker(),
    private val fastConformerModelManager: FastConformerModelManager? = null,
    private val fastConformerOnnxEngine: FastConformerOnnxEngine? = null,
    private val refereeEngine: RecitationRefereeEngine = RecitationRefereeEngine()
) : LiveRecitationRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _fallbackFastState = MutableStateFlow<FastConformerModelState>(
        FastConformerModelState.NotDownloaded()
    )

    private val _session = MutableStateFlow(
        LiveRecitationSessionSnapshot(
            connectionStatusTr = "Hazır • Çevrimdışı Sinir Ağı Hakem Sistemi",
            analyzedByModelName = WhisperModelManager.MODEL_DISPLAY_NAME_TR
        )
    )
    override val session: StateFlow<LiveRecitationSessionSnapshot> = _session.asStateFlow()
    override val whisperModelState: StateFlow<WhisperModelState> = whisperModelManager.state
    override val fastConformerModelState: StateFlow<FastConformerModelState> =
        fastConformerModelManager?.state ?: _fallbackFastState.asStateFlow()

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
        updateActiveEngineModeSnapshot()
    }

    override fun refreshWhisperModelStatus() {
        whisperModelManager.refreshStatus()
        fastConformerModelManager?.refreshStatus()
        updateActiveEngineModeSnapshot()
    }

    override fun downloadFastConformerModel() {
        clearError()
        fastConformerModelManager?.downloadModel()
    }

    override fun cancelFastConformerModelDownload() {
        fastConformerModelManager?.cancelDownload()
    }

    override fun deleteFastConformerModel() {
        stopSession(logPracticeIfEligible = false)
        fastConformerModelManager?.deleteModel()
        updateActiveEngineModeSnapshot()
    }

    override fun downloadBothModels() {
        clearError()
        if (fastConformerModelManager != null && fastConformerModelManager.getModelFiles() == null) {
            fastConformerModelManager.downloadModel()
        }
        if (whisperModelManager.getModelFiles() == null) {
            whisperModelManager.downloadModel()
        }
    }

    private fun resolveActiveEngineMode(): ActiveEngineMode {
        val hasWhisper = whisperModelManager.getModelFiles() != null
        val hasFast = fastConformerModelManager?.getModelFiles() != null
        return when {
            hasFast && hasWhisper -> ActiveEngineMode.DUAL_REFEREE
            hasFast -> ActiveEngineMode.FASTCONFORMER_ONLY
            hasWhisper -> ActiveEngineMode.WHISPER_ONLY
            else -> ActiveEngineMode.NONE
        }
    }

    private fun updateActiveEngineModeSnapshot() {
        val mode = resolveActiveEngineMode()
        val whisperState = whisperModelManager.state.value
        val fastState = fastConformerModelState.value
        val status = when {
            whisperState is WhisperModelState.Downloading -> {
                val pct = (whisperState.progressFraction * 100).toInt()
                "Whisper İndiriliyor (%$pct) • ${whisperState.currentFileLabelTr}"
            }
            fastState is FastConformerModelState.Downloading -> {
                val pct = (fastState.progressFraction * 100).toInt()
                "Tilawi İndiriliyor (%$pct) • ${fastState.currentFileLabelTr}"
            }
            mode == ActiveEngineMode.DUAL_REFEREE ->
                "Hazır • Hakem Modu Aktif (Tilawi + Whisper)"
            mode == ActiveEngineMode.FASTCONFORMER_ONLY ->
                "Hazır • Tilawi FastConformer (Whisper eklenirse Hakem Modu açılır)"
            mode == ActiveEngineMode.WHISPER_ONLY ->
                "Hazır • Whisper Base Kur’an (Tilawi eklenirse Hakem Modu açılır)"
            whisperState is WhisperModelState.Checking || fastState is FastConformerModelState.Checking ->
                "Sinir ağı modelleri kontrol ediliyor..."
            whisperState is WhisperModelState.Error || fastState is FastConformerModelState.Error ->
                "Model Hatası • Tekrar deneyin"
            else -> "Kurulum Gerekli • Çevrimdışı Sinir Ağı İndirin"
        }
        _session.update { snap ->
            snap.copy(
                activeEngineMode = mode,
                connectionStatusTr = if (snap.sessionState == RecitationSessionState.Idle) status else snap.connectionStatusTr
            )
        }
    }

    private fun observeModelState() {
        scope.launch {
            whisperModelManager.state.collect {
                updateActiveEngineModeSnapshot()
            }
        }
        scope.launch {
            fastConformerModelState.collect {
                updateActiveEngineModeSnapshot()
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

        // Non-destructive rolling snapshots every ~2s while reciting (single-flight worker)
        partialSnapshotJob = scope.launch {
            audioRecorder.partialSnapshots.collect { snapshot ->
                if (!_session.value.sessionState.isActiveCapture) return@collect
                if (partialInferenceJob?.isActive == true) return@collect // skip busy frame; next rolling chunk covers it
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

        val fastReady = fastConformerModelManager?.getModelFiles() != null && fastConformerOnnxEngine != null
        val whisperReady = whisperModelManager.getModelFiles() != null
        val activeMode = when {
            fastReady && whisperReady -> ActiveEngineMode.DUAL_REFEREE
            fastReady -> ActiveEngineMode.FASTCONFORMER_ONLY
            whisperReady -> ActiveEngineMode.WHISPER_ONLY
            else -> ActiveEngineMode.NONE
        }
        if (activeMode == ActiveEngineMode.NONE) return

        if (isFinal) {
            _session.update {
                it.copy(
                    sessionState = RecitationSessionState.AnalyzingSegment,
                    connectionStatusTr = when (activeMode) {
                        ActiveEngineMode.DUAL_REFEREE -> "Hakem Sistemi analiz ediyor (Tilawi + Whisper)..."
                        ActiveEngineMode.FASTCONFORMER_ONLY -> "Tilawi FastConformer ayeti analiz ediyor..."
                        else -> "Whisper Base Kur’an ayeti analiz ediyor..."
                    }
                )
            }
        }

        val startCursor = snap.currentWordGlobalIndex.coerceAtLeast(0)
        val expectedWindow = snap.alignedWords
            .drop(startCursor)
            .take(16)
        val priorContext = buildVerifiedPriorContext(snap)

        var latencyTotalMs = 0L
        var fastConfPct: Int? = null
        val decisionResult: Result<RefereeDecision> = runCatching {
            when (activeMode) {
                ActiveEngineMode.DUAL_REFEREE -> {
                    val fastEngine = fastConformerOnnxEngine!!
                    val fastRes = fastEngine.transcribePcm16(segment.pcm16kMonoBytes).getOrThrow()
                    latencyTotalMs += fastRes.latencyMs
                    fastConfPct = (fastRes.meanConfidence * 100f).toInt().coerceIn(0, 100)

                    if (!isFinal) {
                        // Ultra-fast CTC stream for real-time partial tracking
                        refereeEngine.fastSingleDecision(fastRes)
                    } else if (!refereeEngine.shouldSummonWhisperReferee(fastRes, expectedWindow)) {
                        refereeEngine.fastOnlyHighConfidenceDecision(fastRes)
                    } else {
                        _session.update {
                            it.copy(connectionStatusTr = "İkinci hakem (Whisper) doğruluyor...")
                        }
                        val whisperRes = whisperOnnxEngine.transcribePcm16(
                            pcmBytes = segment.pcm16kMonoBytes,
                            maxNewTokens = 112,
                            previousContextArabic = priorContext
                        ).getOrThrow()
                        latencyTotalMs += whisperRes.latencyMs
                        refereeEngine.arbitrateDual(
                            expectedWindowWords = expectedWindow,
                            fastResult = fastRes,
                            whisperResult = whisperRes
                        )
                    }
                }

                ActiveEngineMode.FASTCONFORMER_ONLY -> {
                    val fastEngine = fastConformerOnnxEngine!!
                    val fastRes = fastEngine.transcribePcm16(segment.pcm16kMonoBytes).getOrThrow()
                    latencyTotalMs = fastRes.latencyMs
                    fastConfPct = (fastRes.meanConfidence * 100f).toInt().coerceIn(0, 100)
                    refereeEngine.fastSingleDecision(fastRes)
                }

                ActiveEngineMode.WHISPER_ONLY -> {
                    val whisperRes = whisperOnnxEngine.transcribePcm16(
                        pcmBytes = segment.pcm16kMonoBytes,
                        maxNewTokens = if (isFinal) 112 else 64,
                        previousContextArabic = priorContext
                    ).getOrThrow()
                    latencyTotalMs = whisperRes.latencyMs
                    refereeEngine.whisperSingleDecision(whisperRes)
                }

                ActiveEngineMode.NONE -> error("Aktif sinir ağı modeli bulunamadı.")
            }
        }

        decisionResult.onSuccess { decision ->
            val arabic = decision.selectedTranscriptArabic.trim()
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

            // Both rolling partial snapshots and final VAD/submit segment for this utterance share the exact same utteranceId
            val utteranceId = segment.segmentIndex + 1

            val update = wordTracker.processTranscript(
                utteranceId = utteranceId,
                transcriptArabic = arabic,
                isFinal = isFinal,
                words = _session.value.alignedWords,
                timestampSeconds = _session.value.elapsedSeconds,
                sourceLabelOverrideTr = decision.sourceLabelTr,
                softenToCautionGlobalIndices = if (isFinal) decision.softenToCautionGlobalIndices else emptySet(),
                confirmedByBothModels = isFinal && decision.confirmedByBothModels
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
                val modelBadgeText = when (decision.verdict) {
                    RefereeVerdict.FAST_ONLY_HIGH_CONF -> "${activeMode.badgeTr} • Hızlı Onay (${latencyTotalMs} ms)"
                    RefereeVerdict.AGREED_CORRECT,
                    RefereeVerdict.AGREED_MISTAKE,
                    RefereeVerdict.DISAGREEMENT_WHISPER_OK,
                    RefereeVerdict.DISAGREEMENT_FAST_OK,
                    RefereeVerdict.DISAGREEMENT_UNCERTAIN -> "${decision.verdict.labelTr} (${latencyTotalMs} ms)"
                    else -> "${decision.sourceLabelTr} (${latencyTotalMs} ms)"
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
                    activeEngineMode = activeMode,
                    refereeSummaryTr = decision.summaryTr,
                    lastFastConfidencePercent = fastConfPct ?: cur.lastFastConfidencePercent,
                    analyzedByModelName = modelBadgeText,
                    lastResultWasClear = update.completedRange && combinedFindings.none { it.category.isConfirmedMistake },
                    lastResultSummaryTr = if (update.completedRange) {
                        "Maşallah, seçili ayet aralığı tamamlandı! Doğruluk: %${update.scorePercent ?: 100}"
                    } else cur.lastResultSummaryTr,
                    connectionStatusTr = if (newState == RecitationSessionState.Listening) {
                        "Dinliyor • ${activeMode.badgeTr} (${latencyTotalMs} ms)"
                    } else cur.connectionStatusTr
                )
            }

            if (shouldAutoFinish) {
                finalizeRangeRecitation(update.scorePercent)
            }
        }.onFailure { err ->
            if (err is CancellationException) throw err
            val msg = err.message ?: "Yapay sinir ağı ses analizi sırasında hata oluştu."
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

    /**
     * Returns up to the last 4 already-RECOGNIZED Arabic words strictly before the active cursor.
     * Never exposes unread future words to Whisper, avoiding hallucination over real learner errors.
     */
    private fun buildVerifiedPriorContext(snapshot: LiveRecitationSessionSnapshot): String? {
        val cursor = snapshot.currentWordGlobalIndex
        if (cursor <= 0 || snapshot.alignedWords.isEmpty()) return null
        val verified = snapshot.alignedWords
            .asSequence()
            .filter { it.globalIndex < cursor && it.status == WordAlignmentStatus.RECOGNIZED }
            .toList()
            .takeLast(4)
            .map { it.textArabicUthmani.trim() }
            .filter { it.isNotEmpty() }
        return if (verified.isEmpty()) null else verified.joinToString(" ")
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

        // Check neural model readiness explicitly — never silently reset!
        val activeMode = resolveActiveEngineMode()
        if (activeMode == ActiveEngineMode.NONE) {
            val msg = "Canlı takip için önce yukarıdaki karttan Tilawi FastConformer (~88 MB) veya Whisper Kur’an (~106 MB) modelini indirin. En yüksek doğruluk için ikisini birlikte kurabilirsiniz."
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
                activeEngineMode = activeMode,
                refereeSummaryTr = null,
                lastFastConfidencePercent = null,
                analyzedByModelName = activeMode.labelTr,
                teacherStreamText = "",
                connectionStatusTr = when (activeMode) {
                    ActiveEngineMode.DUAL_REFEREE -> "Hakem modelleri (Tilawi + Whisper) belleğe yükleniyor..."
                    ActiveEngineMode.FASTCONFORMER_ONLY -> "Tilawi FastConformer belleğe yükleniyor..."
                    else -> "Whisper Base Kur’an belleğe yükleniyor..."
                }
            )
        }

        startJob?.cancel()
        startJob = scope.launch {
            var loadedFast = false
            var loadedWhisper = false
            var lastErr: String? = null

            if (activeMode == ActiveEngineMode.DUAL_REFEREE || activeMode == ActiveEngineMode.FASTCONFORMER_ONLY) {
                val fastRes = fastConformerOnnxEngine?.ensureLoaded()
                if (fastRes?.isSuccess == true) {
                    loadedFast = true
                } else {
                    lastErr = fastRes?.exceptionOrNull()?.message
                }
            }

            if (activeMode == ActiveEngineMode.DUAL_REFEREE || activeMode == ActiveEngineMode.WHISPER_ONLY) {
                val whisperRes = whisperOnnxEngine.ensureLoaded()
                if (whisperRes.isSuccess) {
                    loadedWhisper = true
                } else {
                    lastErr = whisperRes.exceptionOrNull()?.message ?: lastErr
                }
            }

            if (!loadedFast && !loadedWhisper) {
                val errMsg = lastErr ?: "Sinir ağı modelleri belleğe yüklenemedi. Modeli silip yeniden indirmeyi deneyin."
                _session.update {
                    it.copy(
                        sessionState = RecitationSessionState.Error(errMsg),
                        lastErrorMessageTr = errMsg,
                        connectionStatusTr = "Model Yükleme Hatası"
                    )
                }
                return@launch
            }

            val resolvedAfterLoad = when {
                loadedFast && loadedWhisper -> ActiveEngineMode.DUAL_REFEREE
                loadedFast -> ActiveEngineMode.FASTCONFORMER_ONLY
                else -> ActiveEngineMode.WHISPER_ONLY
            }
            _session.update {
                it.copy(
                    activeEngineMode = resolvedAfterLoad,
                    analyzedByModelName = resolvedAfterLoad.labelTr
                )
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
        fastConformerOnnxEngine?.release()
    }
}
