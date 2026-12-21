package com.example.data.repository

import com.example.data.engine.AndroidStreamingAudioRecorder
import com.example.data.engine.StreamingRecorderState
import com.example.data.engine.WordAssessmentMerger
import com.example.domain.engine.AITeacherConversationEngine
import com.example.domain.engine.ReferenceRecitationProvider
import com.example.domain.engine.TeacherGuidanceRequest
import com.example.domain.engine.TeacherSegmentAnalysisRequest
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
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Production Live Quran Teacher repository.
 * - Real microphone + Firebase AI Logic (Gemini) ONLY (no mock/demo mode).
 * - Supports all 114 Surahs (auto-loads & caches via QuranRepository).
 * - Uses a sequential Channel queue so in-flight AI analyses are never dropped.
 * - Preserves the last failed recording for one-tap retry.
 */
class LiveRecitationRepositoryImpl(
    private val quranRepository: QuranRepository,
    private val learningProgressRepository: LearningProgressRepository,
    private val audioRecorder: AndroidStreamingAudioRecorder,
    private val referenceRecitationProvider: ReferenceRecitationProvider,
    private val realTeacherEngine: AITeacherConversationEngine
) : LiveRecitationRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _session = MutableStateFlow(LiveRecitationSessionSnapshot())
    override val session: StateFlow<LiveRecitationSessionSnapshot> = _session.asStateFlow()

    private val analysisQueue = Channel<AudioSegment>(capacity = Channel.UNLIMITED)

    private var telemetryJob: Job? = null
    private var segmentCollectorJob: Job? = null
    private var analysisWorkerJob: Job? = null
    private var recorderStateJob: Job? = null
    private var surahsObserverJob: Job? = null
    private var cachedSurahsObserverJob: Job? = null
    private var guidanceJob: Job? = null

    init {
        observeRecorderStreams()
        observeSurahCatalog()
        startSequentialAnalysisWorker()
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

    private fun observeRecorderStreams() {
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
                    StreamingRecorderState.Paused -> {
                        _session.update {
                            it.copy(
                                sessionState = RecitationSessionState.Paused,
                                connectionStatusTr = "Duraklatıldı • Mikrofon Kapalı"
                            )
                        }
                    }
                    StreamingRecorderState.Recording -> {
                        _session.update { snap ->
                            if (snap.sessionState == RecitationSessionState.AnalyzingSegment) snap
                            else snap.copy(
                                sessionState = RecitationSessionState.Listening,
                                connectionStatusTr = if (snap.captureMode == RecitationCaptureMode.AYAH_BY_AYAH) {
                                    "Dinliyor • Bitince 'Kontrol Et'e basın"
                                } else {
                                    "Dinliyor • Akıllı Duraklama (VAD) Aktif"
                                }
                            )
                        }
                    }
                    StreamingRecorderState.Idle -> Unit
                }
            }
        }

        segmentCollectorJob = scope.launch {
            audioRecorder.segments.collect { segment ->
                _session.update { it.copy(pendingQueueCount = it.pendingQueueCount + 1) }
                analysisQueue.trySend(segment)
            }
        }
    }

    private fun startSequentialAnalysisWorker() {
        analysisWorkerJob = scope.launch {
            for (segment in analysisQueue) {
                try {
                    processRealAudioSegment(segment)
                } catch (e: CancellationException) {
                    throw e
                } finally {
                    _session.update {
                        it.copy(pendingQueueCount = (it.pendingQueueCount - 1).coerceAtLeast(0))
                    }
                }
            }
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
                is DataResult.Success -> {
                    ayahs = remoteResult.data
                }
                is DataResult.Error -> {
                    // For Surah 1 offline fallback, import bundled verified Fatiha dataset
                    if (safeSurah == 1) {
                        when (val bundled = quranRepository.importBundledTestDataset()) {
                            is DataResult.Success -> {
                                ayahs = quranRepository.observeAyahs(1).first()
                            }
                            is DataResult.Error -> {
                                _session.update {
                                    it.copy(isLoadingAyahs = false, dataErrorTr = bundled.messageTr)
                                }
                                return
                            }
                        }
                    } else {
                        _session.update {
                            it.copy(isLoadingAyahs = false, dataErrorTr = remoteResult.messageTr)
                        }
                        return
                    }
                }
            }
        }

        if (ayahs.isEmpty()) {
            _session.update {
                it.copy(
                    isLoadingAyahs = false,
                    dataErrorTr = "$safeSurah. sure ayetleri yüklenemedi."
                )
            }
            return
        }

        val surahNameTr = _session.value.availableSurahs
            .firstOrNull { it.number == safeSurah }
            ?.nameTurkish
            ?: com.example.data.local.TurkishSurahMetadata.turkishName(safeSurah, "Sure $safeSurah")

        val maxAyah = ayahs.last().numberInSurah
        val safeStart = startAyah.coerceIn(1, maxAyah)
        val requestedEnd = endAyah ?: maxAyah
        val safeEnd = requestedEnd.coerceIn(safeStart, maxAyah)
        val filtered = ayahs.filter { it.numberInSurah in safeStart..safeEnd }
        val aligned = buildAlignedWords(filtered)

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
            _session.update {
                it.copy(
                    sessionState = RecitationSessionState.Error("Önce çalışılacak sure ve ayet aralığı yüklenmelidir."),
                    connectionStatusTr = "Ayet Verisi Eksik"
                )
            }
            return
        }

        val activeAyahNumber = snap.currentAyah?.numberInSurah ?: snap.startAyah
        val updatedWords = if (snap.captureMode == RecitationCaptureMode.AYAH_BY_AYAH || snap.isRepeatingPassage) {
            WordAssessmentMerger.resetAyahWords(snap.alignedWords, activeAyahNumber)
        } else {
            snap.alignedWords.mapIndexed { idx, w ->
                w.copy(
                    status = if (idx == 0) WordAlignmentStatus.ACTIVE else WordAlignmentStatus.PENDING,
                    heardWordArabic = null
                )
            }
        }

        _session.update {
            it.copy(
                sessionState = RecitationSessionState.Connecting,
                alignedWords = updatedWords,
                elapsedSeconds = 0,
                lastErrorMessageTr = null,
                lastFailedSegment = null,
                lastHeardTranscriptArabic = null,
                lastScorePercent = null,
                lastResultSummaryTr = null,
                lastResultWasClear = false,
                teacherStreamText = "",
                connectionStatusTr = "Bağlanıyor • Mikrofon hazırlanıyor..."
            )
        }

        val started = audioRecorder.start(
            mode = snap.captureMode,
            targetAyahNumber = activeAyahNumber
        )
        if (!started) {
            val err = (audioRecorder.state.value as? StreamingRecorderState.Error)?.messageTr
                ?: "Mikrofon başlatılamadı."
            _session.update {
                it.copy(
                    sessionState = RecitationSessionState.Error(err),
                    lastErrorMessageTr = err,
                    connectionStatusTr = "Mikrofon Hatası"
                )
            }
        } else {
            _session.update {
                it.copy(
                    sessionState = RecitationSessionState.Listening,
                    connectionStatusTr = if (it.captureMode == RecitationCaptureMode.AYAH_BY_AYAH) {
                        "Dinliyor • Ayeti okuyup 'Kontrol Et'e basın"
                    } else {
                        "Dinliyor • Akıllı Duraklama (VAD) Aktif"
                    }
                )
            }
        }
    }

    override fun pauseSession() {
        val snap = _session.value
        if (!snap.sessionState.isActiveCapture) return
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
        _session.update {
            it.copy(
                sessionState = RecitationSessionState.Listening,
                connectionStatusTr = "Bağlı • Gerçek Ses Dinleniyor"
            )
        }
    }

    override fun submitAyahRecording() {
        val snap = _session.value
        val activeAyahNum = snap.currentAyah?.numberInSurah ?: snap.startAyah
        _session.update {
            it.copy(
                sessionState = RecitationSessionState.AnalyzingSegment,
                decibels = 0f,
                telemetryLevels = List(28) { 0.06f },
                connectionStatusTr = "$activeAyahNum. ayet Firebase AI ile inceleniyor..."
            )
        }
        scope.launch {
            audioRecorder.finishAndEmit(targetAyahNumber = activeAyahNum)
        }
    }

    override fun retryLastFailedSegment() {
        val failed = _session.value.lastFailedSegment ?: return
        _session.update {
            it.copy(
                lastFailedSegment = null,
                lastErrorMessageTr = null,
                pendingQueueCount = it.pendingQueueCount + 1,
                sessionState = RecitationSessionState.AnalyzingSegment,
                connectionStatusTr = "Kayıt yeniden analiz ediliyor..."
            )
        }
        analysisQueue.trySend(failed)
    }

    override fun stopSession(logPracticeIfEligible: Boolean) {
        val stateSnapshot = _session.value
        val elapsed = stateSnapshot.elapsedSeconds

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
            scope.launch {
                learningProgressRepository.logPracticeSession(
                    type = PracticeType.LIVE_MONITOR,
                    surahNumber = stateSnapshot.surahNumber,
                    surahNameTurkish = stateSnapshot.surahNameTr,
                    ayahRange = "${stateSnapshot.startAyah}-${stateSnapshot.endAyah}",
                    durationMinutes = mins,
                    notesTr = "Canlı Kur'an Hocası oturumu (${elapsed} sn, ${stateSnapshot.processedSegmentCount} bölüm)"
                )
            }
        }
    }

    override fun selectAyahInRange(ayahNumber: Int) {
        audioRecorder.updateTargetAyah(ayahNumber)
        _session.update { snap ->
            val idx = snap.selectedAyahs.indexOfFirst { it.numberInSurah == ayahNumber }
            if (idx < 0) return@update snap
            val firstWordIdx = snap.alignedWords.indexOfFirst { it.ayahNumber == ayahNumber }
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
            snap.copy(
                alignedWords = updatedWords,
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
                realTeacherEngine.generateGuidance(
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
                            _session.update {
                                it.copy(isTeacherResponding = true, teacherStreamText = "")
                            }
                        }
                        is TeacherStreamEvent.Chunk -> {
                            _session.update {
                                it.copy(
                                    isTeacherResponding = true,
                                    teacherStreamText = event.accumulatedTextTr
                                )
                            }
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
                                    analyzedByModelName = event.modelNameUsed ?: it.analyzedByModelName,
                                    teacherMessages = (it.teacherMessages + teacherMsg).takeLast(16)
                                )
                            }
                        }
                        is TeacherStreamEvent.Error -> {
                            _session.update {
                                it.copy(
                                    isTeacherResponding = false,
                                    lastErrorMessageTr = event.messageTr,
                                    connectionStatusTr = "Bağlantı / AI Hatası",
                                    sessionState = if (it.sessionState.isActiveCapture) {
                                        it.sessionState
                                    } else {
                                        RecitationSessionState.Error(event.messageTr)
                                    },
                                    teacherMessages = (it.teacherMessages + TeacherChatMessage(
                                        id = "err_${UUID.randomUUID().toString().take(5)}",
                                        role = TeacherMessageRole.SYSTEM,
                                        textTr = event.messageTr,
                                        timestampSeconds = it.elapsedSeconds,
                                        isMockData = false
                                    )).takeLast(16)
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
                    connectionStatusTr = "Hazır • Firebase AI Logic"
                )
            } else {
                snap.copy(dataErrorTr = null, lastErrorMessageTr = null)
            }
        }
    }

    override fun release() {
        stopSession(logPracticeIfEligible = false)
        telemetryJob?.cancel()
        segmentCollectorJob?.cancel()
        analysisWorkerJob?.cancel()
        recorderStateJob?.cancel()
        surahsObserverJob?.cancel()
        cachedSurahsObserverJob?.cancel()
        guidanceJob?.cancel()
        analysisQueue.close()
    }

    private suspend fun processRealAudioSegment(segment: AudioSegment) {
        val snap = _session.value
        val targetAyahNum = segment.targetAyahNumber ?: snap.currentAyah?.numberInSurah ?: snap.startAyah
        val activeAyah = snap.selectedAyahs.firstOrNull { it.numberInSurah == targetAyahNum }
            ?: snap.currentAyah
            ?: snap.selectedAyahs.firstOrNull()
            ?: return

        if (segment.isLikelyNoise && snap.captureMode == RecitationCaptureMode.CONTINUOUS_VAD) {
            val noiseFinding = RecitationFinding(
                id = "noise_${segment.segmentIndex}_${UUID.randomUUID().toString().take(5)}",
                timestampSeconds = segment.startOffsetSeconds,
                surahNumber = activeAyah.surahNumber,
                ayahNumber = activeAyah.numberInSurah,
                category = FindingCategory.BACKGROUND_NOISE,
                confidenceLabelTr = "Ortam Algılama",
                titleTr = "Düşük Ses / Arka Plan Gürültüsü",
                explanationTr = "Bu bölümde okuma sesi yeterince net algılanamadı.",
                correctionTipTr = "Mikrofona biraz daha yaklaşıp sessiz bir ortamda bu bölümü tekrar okuyabilirsiniz.",
                sourceLabelTr = "Ses Seviyesi Kontrolü",
                isMockData = false
            )
            _session.update {
                it.copy(
                    processedSegmentCount = it.processedSegmentCount + 1,
                    findings = (listOf(noiseFinding) + it.findings).take(40),
                    connectionStatusTr = "Bağlı • Düşük ses / gürültü algılandı"
                )
            }
            return
        }

        _session.update {
            it.copy(
                sessionState = RecitationSessionState.AnalyzingSegment,
                connectionStatusTr = "${activeAyah.numberInSurah}. ayet yapay zekâ ile analiz ediliyor..."
            )
        }

        try {
            realTeacherEngine.reviewAudioSegment(
                TeacherSegmentAnalysisRequest(
                    segment = segment,
                    surahNameTr = snap.surahNameTr,
                    expectedAyahs = snap.selectedAyahs,
                    activeAyah = activeAyah,
                    specializedFindings = emptyList(),
                    isRepeatingPassage = snap.isRepeatingPassage
                )
            ).collect { event ->
                when (event) {
                    TeacherStreamEvent.Started -> {
                        _session.update { it.copy(isTeacherResponding = true) }
                    }
                    is TeacherStreamEvent.Chunk -> {
                        _session.update {
                            it.copy(teacherStreamText = event.accumulatedTextTr)
                        }
                    }
                    is TeacherStreamEvent.Completed -> {
                        val teacherMsg = TeacherChatMessage(
                            id = "seg_${segment.segmentIndex}_${UUID.randomUUID().toString().take(5)}",
                            role = TeacherMessageRole.TEACHER,
                            textTr = event.fullTextTr,
                            timestampSeconds = segment.startOffsetSeconds,
                            isMockData = false
                        )
                        _session.update { current ->
                            val updatedWords = WordAssessmentMerger.applyToAyah(
                                currentWords = current.alignedWords,
                                targetAyahNumber = activeAyah.numberInSurah,
                                assessments = event.wordAssessments
                            )
                            val newFindings = if (event.isRecitationClear && event.findings.isEmpty()) {
                                listOf(
                                    RecitationFinding(
                                        id = "ok_${segment.segmentIndex}_${UUID.randomUUID().toString().take(5)}",
                                        timestampSeconds = segment.startOffsetSeconds,
                                        surahNumber = activeAyah.surahNumber,
                                        ayahNumber = activeAyah.numberInSurah,
                                        category = FindingCategory.CORRECT_RECITATION,
                                        confidenceLabelTr = "AI Değerlendirmesi",
                                        titleTr = "${activeAyah.numberInSurah}. Ayet Temiz Okundu",
                                        explanationTr = event.fullTextTr,
                                        correctionTipTr = "Tebrikler! Bir sonraki ayete geçebilir veya akıcılık için tekrar okuyabilirsiniz.",
                                        sourceLabelTr = "Firebase AI Logic (${event.modelNameUsed ?: "Gemini"})",
                                        isMockData = false
                                    )
                                )
                            } else {
                                event.findings
                            }

                            val stillRecording = audioRecorder.state.value == StreamingRecorderState.Recording
                            current.copy(
                                processedSegmentCount = current.processedSegmentCount + 1,
                                alignedWords = updatedWords,
                                findings = (newFindings + current.findings).take(40),
                                lastHeardTranscriptArabic = event.heardTranscriptArabic,
                                lastScorePercent = event.scorePercent,
                                lastResultSummaryTr = event.fullTextTr,
                                lastResultWasClear = event.isRecitationClear,
                                analyzedByModelName = event.modelNameUsed ?: current.analyzedByModelName,
                                lastFailedSegment = null,
                                lastErrorMessageTr = null,
                                teacherStreamText = event.fullTextTr,
                                teacherMessages = (current.teacherMessages + teacherMsg).takeLast(16),
                                isTeacherResponding = false,
                                sessionState = when {
                                    stillRecording -> RecitationSessionState.Listening
                                    current.sessionState == RecitationSessionState.Paused -> RecitationSessionState.Paused
                                    else -> RecitationSessionState.Completed
                                },
                                connectionStatusTr = if (stillRecording) {
                                    "Bağlı • Gerçek Ses Dinleniyor"
                                } else {
                                    "Analiz Tamamlandı (${activeAyah.numberInSurah}. ayet)"
                                }
                            )
                        }
                    }
                    is TeacherStreamEvent.Error -> {
                        val stillRecording = audioRecorder.state.value == StreamingRecorderState.Recording
                        _session.update { current ->
                            current.copy(
                                lastFailedSegment = segment,
                                lastErrorMessageTr = event.messageTr,
                                isTeacherResponding = false,
                                sessionState = if (stillRecording) {
                                    RecitationSessionState.Listening
                                } else {
                                    RecitationSessionState.Error(event.messageTr)
                                },
                                connectionStatusTr = "Analiz Başarısız • Yeniden Denenebilir",
                                teacherMessages = (current.teacherMessages + TeacherChatMessage(
                                    id = "serr_${UUID.randomUUID().toString().take(5)}",
                                    role = TeacherMessageRole.SYSTEM,
                                    textTr = event.messageTr,
                                    timestampSeconds = segment.startOffsetSeconds,
                                    isMockData = false
                                )).takeLast(16)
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
