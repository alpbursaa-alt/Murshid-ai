package com.example.data.repository

import com.example.data.engine.AndroidStreamingAudioRecorder
import com.example.data.engine.StreamingRecorderState
import com.example.domain.engine.AITeacherConversationEngine
import com.example.domain.engine.PhoneticAnalysisEngine
import com.example.domain.engine.QuranSpeechRecognitionEngine
import com.example.domain.engine.QuranWordAlignmentEngine
import com.example.domain.engine.ReferenceRecitationProvider
import com.example.domain.engine.TajweedAssessmentEngine
import com.example.domain.engine.TeacherGuidanceRequest
import com.example.domain.engine.TeacherSegmentAnalysisRequest
import com.example.domain.engine.TeacherStreamEvent
import com.example.domain.model.AlignedQuranWord
import com.example.domain.model.AnalysisMode
import com.example.domain.model.AudioSegment
import com.example.domain.model.Ayah
import com.example.domain.model.DataResult
import com.example.domain.model.LiveRecitationSessionSnapshot
import com.example.domain.model.PracticeType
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.sin

class LiveRecitationRepositoryImpl(
    private val quranRepository: QuranRepository,
    private val learningProgressRepository: LearningProgressRepository,
    private val audioRecorder: AndroidStreamingAudioRecorder,
    private val referenceRecitationProvider: ReferenceRecitationProvider,
    private val realSpeechEngine: QuranSpeechRecognitionEngine,
    private val realAlignmentEngine: QuranWordAlignmentEngine,
    private val realPhoneticEngine: PhoneticAnalysisEngine,
    private val realTajweedEngine: TajweedAssessmentEngine,
    private val realTeacherEngine: AITeacherConversationEngine,
    private val mockSpeechEngine: QuranSpeechRecognitionEngine,
    private val mockAlignmentEngine: QuranWordAlignmentEngine,
    private val mockTeacherEngine: AITeacherConversationEngine
) : LiveRecitationRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _session = MutableStateFlow(LiveRecitationSessionSnapshot())
    override val session: StateFlow<LiveRecitationSessionSnapshot> = _session.asStateFlow()

    private var telemetryJob: Job? = null
    private var segmentCollectorJob: Job? = null
    private var recorderStateJob: Job? = null
    private var mockLoopJob: Job? = null
    private var guidanceJob: Job? = null
    private var segmentAnalysisJob: Job? = null

    private var isMockPaused: Boolean = false
    private var mockElapsedSeconds: Int = 0
    private var mockSegmentIdx: Int = 0

    init {
        observeRecorderStreams()
    }

    private fun observeRecorderStreams() {
        telemetryJob = scope.launch {
            audioRecorder.telemetry.collect { telemetry ->
                if (_session.value.mode == AnalysisMode.FIREBASE_AI_LOGIC &&
                    _session.value.sessionState.isActiveCapture
                ) {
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
                if (_session.value.mode != AnalysisMode.FIREBASE_AI_LOGIC) return@collect
                when (recState) {
                    is StreamingRecorderState.Error -> {
                        _session.update {
                            it.copy(
                                sessionState = RecitationSessionState.Error(recState.messageTr),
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
                        if (_session.value.sessionState !is RecitationSessionState.AnalyzingSegment) {
                            _session.update {
                                it.copy(
                                    sessionState = RecitationSessionState.Listening,
                                    connectionStatusTr = "Bağlı • Gerçek Ses Dinleniyor"
                                )
                            }
                        }
                    }
                    StreamingRecorderState.Idle -> Unit
                }
            }
        }

        segmentCollectorJob = scope.launch {
            audioRecorder.segments.collect { segment ->
                if (_session.value.mode == AnalysisMode.FIREBASE_AI_LOGIC) {
                    processRealAudioSegment(segment)
                }
            }
        }
    }

    override suspend fun loadAlFatihaRange(startAyah: Int, endAyah: Int) {
        _session.update { it.copy(isLoadingAyahs = true, dataErrorTr = null) }

        var ayahs = quranRepository.observeAyahs(1).first()
        if (ayahs.size < 7) {
            when (val importResult = quranRepository.importBundledTestDataset()) {
                is DataResult.Success -> {
                    ayahs = quranRepository.observeAyahs(1).first()
                }
                is DataResult.Error -> {
                    _session.update {
                        it.copy(
                            isLoadingAyahs = false,
                            dataErrorTr = importResult.messageTr
                        )
                    }
                    return
                }
            }
        }

        if (ayahs.isEmpty()) {
            _session.update {
                it.copy(
                    isLoadingAyahs = false,
                    dataErrorTr = "Fâtiha Suresi doğrulanmış veri seti yüklenemedi."
                )
            }
            return
        }

        val safeStart = startAyah.coerceIn(1, ayahs.last().numberInSurah)
        val safeEnd = endAyah.coerceIn(safeStart, ayahs.last().numberInSurah)
        val filtered = ayahs.filter { it.numberInSurah in safeStart..safeEnd }
        val aligned = buildAlignedWords(filtered)

        _session.update {
            it.copy(
                surahNumber = 1,
                surahNameTr = "Fâtiha",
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

    override fun setAnalysisMode(mode: AnalysisMode) {
        if (_session.value.mode == mode) return
        stopSession(logPracticeIfEligible = false)
        _session.update {
            val resetWords = it.alignedWords.mapIndexed { idx, w ->
                w.copy(status = if (idx == 0) WordAlignmentStatus.ACTIVE else WordAlignmentStatus.PENDING)
            }
            it.copy(
                mode = mode,
                sessionState = RecitationSessionState.Idle,
                alignedWords = resetWords,
                currentAyahIndex = 0,
                currentWordGlobalIndex = if (resetWords.isNotEmpty()) 0 else -1,
                elapsedSeconds = 0,
                decibels = 0f,
                telemetryLevels = List(28) { 0.06f },
                processedSegmentCount = 0,
                findings = emptyList(),
                teacherStreamText = "",
                isTeacherResponding = false,
                connectionStatusTr = when (mode) {
                    AnalysisMode.FIREBASE_AI_LOGIC -> "Hazır • Firebase AI Logic"
                    AnalysisMode.UI_TEST_MOCK -> "Hazır • UI Test / Demo (Simülasyon)"
                }
            )
        }
    }

    override fun startSession() {
        val snap = _session.value
        if (snap.selectedAyahs.isEmpty()) {
            _session.update {
                it.copy(
                    sessionState = RecitationSessionState.Error("Önce çalışılacak ayet aralığı yüklenmelidir."),
                    connectionStatusTr = "Ayet Verisi Eksik"
                )
            }
            return
        }

        // Reset word alignment for a fresh pass
        val resetWords = snap.alignedWords.mapIndexed { idx, w ->
            w.copy(status = if (idx == 0) WordAlignmentStatus.ACTIVE else WordAlignmentStatus.PENDING)
        }
        _session.update {
            it.copy(
                sessionState = RecitationSessionState.Connecting,
                alignedWords = resetWords,
                currentAyahIndex = if (it.isRepeatingPassage) it.currentAyahIndex else 0,
                currentWordGlobalIndex = if (resetWords.isNotEmpty()) 0 else -1,
                elapsedSeconds = 0,
                processedSegmentCount = 0,
                findings = if (it.isRepeatingPassage) it.findings else emptyList(),
                teacherStreamText = "",
                connectionStatusTr = when (it.mode) {
                    AnalysisMode.FIREBASE_AI_LOGIC -> "Bağlanıyor • Mikrofon hazırlanıyor..."
                    AnalysisMode.UI_TEST_MOCK -> "UI Test / Demo başlatılıyor..."
                }
            )
        }

        when (snap.mode) {
            AnalysisMode.FIREBASE_AI_LOGIC -> {
                val started = audioRecorder.start()
                if (!started) {
                    val err = (audioRecorder.state.value as? StreamingRecorderState.Error)?.messageTr
                        ?: "Mikrofon başlatılamadı."
                    _session.update {
                        it.copy(
                            sessionState = RecitationSessionState.Error(err),
                            connectionStatusTr = "Mikrofon Hatası"
                        )
                    }
                } else {
                    _session.update {
                        it.copy(
                            sessionState = RecitationSessionState.Listening,
                            connectionStatusTr = "Bağlı • Gerçek Ses Dinleniyor"
                        )
                    }
                }
            }

            AnalysisMode.UI_TEST_MOCK -> {
                startMockSimulationLoop()
            }
        }
    }

    override fun pauseSession() {
        val snap = _session.value
        if (!snap.sessionState.isActiveCapture) return

        when (snap.mode) {
            AnalysisMode.FIREBASE_AI_LOGIC -> audioRecorder.pause()
            AnalysisMode.UI_TEST_MOCK -> isMockPaused = true
        }
        _session.update {
            it.copy(
                sessionState = RecitationSessionState.Paused,
                connectionStatusTr = when (it.mode) {
                    AnalysisMode.FIREBASE_AI_LOGIC -> "Duraklatıldı • Mikrofon Kapalı"
                    AnalysisMode.UI_TEST_MOCK -> "Duraklatıldı • UI Test Modu"
                }
            )
        }
    }

    override fun resumeSession() {
        val snap = _session.value
        if (snap.sessionState != RecitationSessionState.Paused) return

        when (snap.mode) {
            AnalysisMode.FIREBASE_AI_LOGIC -> audioRecorder.resume()
            AnalysisMode.UI_TEST_MOCK -> isMockPaused = false
        }
        _session.update {
            it.copy(
                sessionState = RecitationSessionState.Listening,
                connectionStatusTr = when (it.mode) {
                    AnalysisMode.FIREBASE_AI_LOGIC -> "Bağlı • Gerçek Ses Dinleniyor"
                    AnalysisMode.UI_TEST_MOCK -> "UI Test / Demo • Simülasyon Çalışıyor"
                }
            )
        }
    }

    override fun stopSession(logPracticeIfEligible: Boolean) {
        val elapsed = _session.value.elapsedSeconds
        val mode = _session.value.mode
        val stateSnapshot = _session.value

        mockLoopJob?.cancel()
        mockLoopJob = null
        isMockPaused = false
        segmentAnalysisJob?.cancel()
        segmentAnalysisJob = null

        audioRecorder.stop()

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
                connectionStatusTr = when (it.mode) {
                    AnalysisMode.FIREBASE_AI_LOGIC -> "Oturum Durduruldu • Mikrofon Kapalı"
                    AnalysisMode.UI_TEST_MOCK -> "UI Test Simülasyonu Durduruldu"
                }
            )
        }

        if (logPracticeIfEligible && mode == AnalysisMode.FIREBASE_AI_LOGIC && elapsed >= 5) {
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
            val updatedWords = snap.alignedWords.map { word ->
                if (word.ayahNumber == ayahNumber) {
                    word.copy(
                        status = if (word.wordIndexInAyah == 1) WordAlignmentStatus.ACTIVE
                        else WordAlignmentStatus.PENDING
                    )
                } else {
                    word
                }
            }
            snap.copy(
                alignedWords = updatedWords,
                isRepeatingPassage = true,
                repeatingAyahNumber = ayahNumber
            )
        }
    }

    override fun stopRepeatMode() {
        _session.update { it.copy(isRepeatingPassage = false, repeatingAyahNumber = null) }
    }

    override fun requestTeacherGuidance(questionTr: String?, finding: RecitationFinding?) {
        val snap = _session.value
        guidanceJob?.cancel()

        val activeEngine = if (snap.mode == AnalysisMode.FIREBASE_AI_LOGIC) {
            realTeacherEngine
        } else {
            mockTeacherEngine
        }

        if (!questionTr.isNullOrBlank()) {
            val learnerMsg = TeacherChatMessage(
                id = "u_${UUID.randomUUID().toString().take(6)}",
                role = TeacherMessageRole.LEARNER,
                textTr = questionTr,
                timestampSeconds = snap.elapsedSeconds,
                isMockData = snap.mode == AnalysisMode.UI_TEST_MOCK
            )
            _session.update { it.copy(teacherMessages = it.teacherMessages + learnerMsg) }
        }

        guidanceJob = scope.launch {
            try {
                activeEngine.generateGuidance(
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
                                isMockData = activeEngine.isMockEngine
                            )
                            _session.update {
                                it.copy(
                                    isTeacherResponding = false,
                                    teacherStreamText = event.fullTextTr,
                                    teacherMessages = (it.teacherMessages + teacherMsg).takeLast(12)
                                )
                            }
                        }
                        is TeacherStreamEvent.Error -> {
                            _session.update {
                                it.copy(
                                    isTeacherResponding = false,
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
                                    )).takeLast(12)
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
                    connectionStatusTr = when (snap.mode) {
                        AnalysisMode.FIREBASE_AI_LOGIC -> "Hazır • Firebase AI Logic"
                        AnalysisMode.UI_TEST_MOCK -> "Hazır • UI Test / Demo (Simülasyon)"
                    }
                )
            } else {
                snap.copy(dataErrorTr = null)
            }
        }
    }

    override fun release() {
        stopSession(logPracticeIfEligible = false)
        telemetryJob?.cancel()
        segmentCollectorJob?.cancel()
        recorderStateJob?.cancel()
        guidanceJob?.cancel()
    }

    private fun processRealAudioSegment(segment: AudioSegment) {
        val snap = _session.value
        val activeAyah = snap.currentAyah ?: snap.selectedAyahs.firstOrNull() ?: return

        segmentAnalysisJob?.cancel()
        segmentAnalysisJob = scope.launch {
            _session.update {
                it.copy(
                    sessionState = RecitationSessionState.AnalyzingSegment,
                    connectionStatusTr = "Bölüm #${segment.segmentIndex + 1} analiz ediliyor..."
                )
            }

            // 1. Modular specialized engines (honestly mark unvalidated models as incomplete/noise)
            val speechOut = realSpeechEngine.recognizeSegment(segment, snap.selectedAyahs)
            val alignOut = realAlignmentEngine.alignRecognizedWords(
                recognizedWordsArabic = speechOut.recognizedWordsArabic,
                currentWords = snap.alignedWords,
                timestampSeconds = segment.startOffsetSeconds
            )
            val phoneticOut = realPhoneticEngine.analyzePhonetics(segment, activeAyah, alignOut.updatedWords)
            val tajweedOut = realTajweedEngine.assessTajweed(segment, activeAyah, alignOut.updatedWords)

            val specializedFindings = alignOut.findings + phoneticOut.findings + tajweedOut.findings

            // If segment is pure silence/noise, report honestly without burning an AI call
            if (segment.isLikelyNoise) {
                _session.update {
                    it.copy(
                        processedSegmentCount = it.processedSegmentCount + 1,
                        findings = (specializedFindings + it.findings).take(30),
                        sessionState = if (it.sessionState == RecitationSessionState.Paused) {
                            RecitationSessionState.Paused
                        } else {
                            RecitationSessionState.Listening
                        },
                        connectionStatusTr = "Bağlı • Düşük ses / gürültü algılandı"
                    )
                }
                return@launch
            }

            // 2. Real Firebase AI Logic multimodal WAV audio review
            try {
                realTeacherEngine.reviewAudioSegment(
                    TeacherSegmentAnalysisRequest(
                        segment = segment,
                        surahNameTr = snap.surahNameTr,
                        expectedAyahs = snap.selectedAyahs,
                        activeAyah = activeAyah,
                        specializedFindings = specializedFindings,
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
                            val combined = event.findings + specializedFindings
                            val teacherMsg = TeacherChatMessage(
                                id = "seg_${segment.segmentIndex}_${UUID.randomUUID().toString().take(5)}",
                                role = TeacherMessageRole.TEACHER,
                                textTr = event.fullTextTr,
                                timestampSeconds = segment.startOffsetSeconds,
                                isMockData = false
                            )
                            _session.update { current ->
                                current.copy(
                                    processedSegmentCount = current.processedSegmentCount + 1,
                                    alignedWords = alignOut.updatedWords,
                                    findings = (combined + current.findings).take(30),
                                    teacherStreamText = event.fullTextTr,
                                    teacherMessages = (current.teacherMessages + teacherMsg).takeLast(12),
                                    isTeacherResponding = false,
                                    sessionState = when (current.sessionState) {
                                        RecitationSessionState.Paused -> RecitationSessionState.Paused
                                        RecitationSessionState.Idle,
                                        RecitationSessionState.Completed -> current.sessionState
                                        else -> RecitationSessionState.Listening
                                    },
                                    connectionStatusTr = "Bağlı • Gerçek Ses Dinleniyor"
                                )
                            }
                        }
                        is TeacherStreamEvent.Error -> {
                            _session.update { current ->
                                current.copy(
                                    processedSegmentCount = current.processedSegmentCount + 1,
                                    findings = (specializedFindings + current.findings).take(30),
                                    isTeacherResponding = false,
                                    sessionState = if (current.sessionState.isActiveCapture) {
                                        RecitationSessionState.Listening
                                    } else {
                                        RecitationSessionState.Error(event.messageTr)
                                    },
                                    connectionStatusTr = "AI Analiz Uyarısı",
                                    teacherMessages = (current.teacherMessages + TeacherChatMessage(
                                        id = "serr_${UUID.randomUUID().toString().take(5)}",
                                        role = TeacherMessageRole.SYSTEM,
                                        textTr = event.messageTr,
                                        timestampSeconds = segment.startOffsetSeconds,
                                        isMockData = false
                                    )).takeLast(12)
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

    private fun startMockSimulationLoop() {
        mockLoopJob?.cancel()
        isMockPaused = false
        mockElapsedSeconds = 0
        mockSegmentIdx = 0

        _session.update {
            it.copy(
                sessionState = RecitationSessionState.Listening,
                connectionStatusTr = "UI Test / Demo • Simülasyon Çalışıyor"
            )
        }

        mockLoopJob = scope.launch {
            var tick = 0
            while (isActive) {
                delay(200L)
                if (isMockPaused) continue

                tick++
                val levels = List(28) { idx ->
                    val phase = (tick * 0.45) + (idx * 0.38)
                    (0.22f + 0.58f * ((sin(phase) + 1.0) / 2.0).toFloat()).coerceIn(0.08f, 0.95f)
                }
                if (tick % 5 == 0) mockElapsedSeconds++

                _session.update {
                    it.copy(
                        telemetryLevels = levels,
                        decibels = 52f + (sin(tick * 0.5) * 10.0).toFloat(),
                        elapsedSeconds = mockElapsedSeconds
                    )
                }

                // Emit one clearly-marked UI TEST mock segment every 3.0 seconds
                if (tick % 15 == 0) {
                    val current = _session.value
                    val fakeSegment = AudioSegment(
                        segmentIndex = mockSegmentIdx++,
                        pcm16kMonoBytes = ByteArray(0),
                        wavBytes = ByteArray(0),
                        durationMs = 3_000L,
                        startOffsetSeconds = mockElapsedSeconds,
                        rmsDecibels = 55f,
                        isLikelyNoise = false
                    )
                    val speechOut = mockSpeechEngine.recognizeSegment(fakeSegment, current.selectedAyahs)
                    val alignOut = mockAlignmentEngine.alignRecognizedWords(
                        recognizedWordsArabic = speechOut.recognizedWordsArabic,
                        currentWords = current.alignedWords,
                        timestampSeconds = mockElapsedSeconds
                    )
                    val targetAyahIdx = alignOut.currentAyahNumber?.let { num ->
                        current.selectedAyahs.indexOfFirst { it.numberInSurah == num }.takeIf { it >= 0 }
                    } ?: current.currentAyahIndex

                    mockTeacherEngine.reviewAudioSegment(
                        TeacherSegmentAnalysisRequest(
                            segment = fakeSegment,
                            surahNameTr = current.surahNameTr,
                            expectedAyahs = current.selectedAyahs,
                            activeAyah = current.selectedAyahs.getOrNull(targetAyahIdx),
                            specializedFindings = emptyList(),
                            isRepeatingPassage = current.isRepeatingPassage
                        )
                    ).collect { event ->
                        when (event) {
                            TeacherStreamEvent.Started -> Unit
                            is TeacherStreamEvent.Chunk -> {
                                _session.update {
                                    it.copy(teacherStreamText = event.accumulatedTextTr)
                                }
                            }
                            is TeacherStreamEvent.Completed -> {
                                val msg = TeacherChatMessage(
                                    id = "m_${fakeSegment.segmentIndex}_${UUID.randomUUID().toString().take(4)}",
                                    role = TeacherMessageRole.TEACHER,
                                    textTr = event.fullTextTr,
                                    timestampSeconds = mockElapsedSeconds,
                                    isMockData = true
                                )
                                _session.update { snap ->
                                    snap.copy(
                                        alignedWords = alignOut.updatedWords,
                                        currentAyahIndex = targetAyahIdx,
                                        currentWordGlobalIndex = alignOut.currentWordGlobalIndex,
                                        processedSegmentCount = snap.processedSegmentCount + 1,
                                        findings = (event.findings + snap.findings).take(24),
                                        teacherStreamText = event.fullTextTr,
                                        teacherMessages = (snap.teacherMessages + msg).takeLast(12)
                                    )
                                }
                            }
                            is TeacherStreamEvent.Error -> Unit
                        }
                    }

                    // Stop simulation gracefully once all mock words are traversed
                    val allDone = _session.value.alignedWords.isNotEmpty() &&
                        _session.value.alignedWords.none {
                            it.status == WordAlignmentStatus.PENDING || it.status == WordAlignmentStatus.ACTIVE
                        }
                    if (allDone) {
                        _session.update {
                            it.copy(
                                sessionState = RecitationSessionState.Completed,
                                decibels = 0f,
                                telemetryLevels = List(28) { 0.06f },
                                connectionStatusTr = "UI Test Simülasyonu Tamamlandı"
                            )
                        }
                        break
                    }
                }
            }
        }
    }
}
