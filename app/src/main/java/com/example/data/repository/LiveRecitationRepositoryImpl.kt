package com.example.data.repository

import com.example.data.engine.AndroidOnDeviceArabicSpeechEngine
import com.example.data.engine.LocalQuranWordTracker
import com.example.data.engine.LocalSpeechEngineState
import com.example.data.engine.LocalSpeechTranscriptEvent
import com.example.data.engine.WordAssessmentMerger
import com.example.data.local.TurkishSurahMetadata
import com.example.domain.engine.AITeacherConversationEngine
import com.example.domain.engine.ReferenceRecitationProvider
import com.example.domain.engine.TeacherGuidanceRequest
import com.example.domain.engine.TeacherStreamEvent
import com.example.domain.model.AlignedQuranWord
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
 * 100% local, zero-cloud Live Quran Teacher repository.
 * - Uses Android's built-in on-device SpeechRecognizer (ar-SA) with partial results.
 * - Uses LocalQuranWordTracker for dynamic Tarteel-style word-by-word highlighting & correction.
 * - Zero Firebase, zero Gemini API, zero API keys required.
 */
class LiveRecitationRepositoryImpl(
    private val quranRepository: QuranRepository,
    private val learningProgressRepository: LearningProgressRepository,
    private val localSpeechEngine: AndroidOnDeviceArabicSpeechEngine,
    private val referenceRecitationProvider: ReferenceRecitationProvider,
    private val guidanceEngine: AITeacherConversationEngine,
    private val wordTracker: LocalQuranWordTracker = LocalQuranWordTracker()
) : LiveRecitationRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _session = MutableStateFlow(LiveRecitationSessionSnapshot())
    override val session: StateFlow<LiveRecitationSessionSnapshot> = _session.asStateFlow()

    private var telemetryJob: Job? = null
    private var transcriptJob: Job? = null
    private var engineStateJob: Job? = null
    private var surahsObserverJob: Job? = null
    private var cachedSurahsObserverJob: Job? = null
    private var guidanceJob: Job? = null

    init {
        observeLocalSpeechStreams()
        observeSurahCatalog()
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

    private fun observeLocalSpeechStreams() {
        telemetryJob = scope.launch {
            localSpeechEngine.telemetry.collect { telemetry ->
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

        engineStateJob = scope.launch {
            localSpeechEngine.state.collect { engineState ->
                when (engineState) {
                    is LocalSpeechEngineState.Error -> {
                        _session.update {
                            it.copy(
                                sessionState = RecitationSessionState.Error(engineState.messageTr),
                                lastErrorMessageTr = engineState.messageTr,
                                connectionStatusTr = "Ses Tanıma Hatası"
                            )
                        }
                    }
                    LocalSpeechEngineState.Paused -> {
                        _session.update {
                            it.copy(
                                sessionState = RecitationSessionState.Paused,
                                connectionStatusTr = "Duraklatıldı • Mikrofon Kapalı"
                            )
                        }
                    }
                    is LocalSpeechEngineState.Listening -> {
                        _session.update {
                            val label = if (engineState.isOnDevice) {
                                "Canlı Dinliyor • Cihaz İçi Model (Çevrimdışı)"
                            } else {
                                "Canlı Dinliyor • Yerel Tercihli Tanıma (ar-SA)"
                            }
                            it.copy(
                                sessionState = RecitationSessionState.Listening,
                                connectionStatusTr = label
                            )
                        }
                    }
                    LocalSpeechEngineState.Starting -> {
                        _session.update {
                            it.copy(
                                sessionState = RecitationSessionState.Connecting,
                                connectionStatusTr = "Mikrofon ve Arapça model hazırlanıyor..."
                            )
                        }
                    }
                    LocalSpeechEngineState.Idle -> Unit
                }
            }
        }

        transcriptJob = scope.launch {
            localSpeechEngine.transcripts.collect { event ->
                handleTranscriptEvent(event)
            }
        }
    }

    private fun handleTranscriptEvent(event: LocalSpeechTranscriptEvent) {
        val snap = _session.value
        if (snap.alignedWords.isEmpty()) return

        val update = wordTracker.processTranscript(
            utteranceId = event.utteranceId,
            transcriptArabic = event.transcriptArabic,
            isFinal = event.isFinal,
            words = snap.alignedWords,
            timestampSeconds = snap.elapsedSeconds
        )

        val nextAyahIdx = snap.selectedAyahs
            .indexOfFirst { it.numberInSurah == update.currentAyahNumber }
            .takeIf { it >= 0 } ?: snap.currentAyahIndex

        val shouldCompleteAyah = snap.captureMode == RecitationCaptureMode.AYAH_BY_AYAH &&
            snap.currentAyah?.numberInSurah != update.currentAyahNumber &&
            update.newlyRecognizedCount > 0

        _session.update { current ->
            val combinedFindings = if (update.newFindings.isNotEmpty()) {
                (update.newFindings + current.findings).take(50)
            } else {
                current.findings
            }
            current.copy(
                alignedWords = update.updatedWords,
                currentAyahIndex = if (snap.captureMode == RecitationCaptureMode.CONTINUOUS_VAD) nextAyahIdx else current.currentAyahIndex,
                currentWordGlobalIndex = update.currentWordGlobalIndex,
                processedSegmentCount = current.processedSegmentCount + if (event.isFinal) 1 else 0,
                findings = combinedFindings,
                lastHeardTranscriptArabic = event.transcriptArabic,
                lastScorePercent = update.scorePercent,
                analyzedByModelName = guidanceEngine.engineNameTr,
                lastResultWasClear = update.completedRange && combinedFindings.none { it.category.isConfirmedMistake },
                lastResultSummaryTr = if (update.completedRange) {
                    "Maşallah, seçili ayet aralığı tamamlandı! Doğruluk: %${update.scorePercent ?: 100}"
                } else current.lastResultSummaryTr
            )
        }

        if (update.completedRange || shouldCompleteAyah) {
            finalizeRangeRecitation(update.scorePercent)
        }
    }

    private fun finalizeRangeRecitation(scorePercent: Int?) {
        localSpeechEngine.stop()
        val snap = _session.value
        val activeAyah = snap.currentAyah
        val hasMistakes = snap.mistakeCount > 0
        val celebration = if (!hasMistakes && activeAyah != null) {
            listOf(
                RecitationFinding(
                    id = "loc_ok_${activeAyah.numberInSurah}_${UUID.randomUUID().toString().take(5)}",
                    timestampSeconds = snap.elapsedSeconds,
                    surahNumber = activeAyah.surahNumber,
                    ayahNumber = activeAyah.numberInSurah,
                    category = FindingCategory.CORRECT_RECITATION,
                    confidenceLabelTr = "Yerel Kelime Eşleşme",
                    titleTr = "${snap.surahNameTr} Okuması Tamamlandı",
                    explanationTr = "Tüm kelimeler yerel takip motoru tarafından doğrulandı (%${scorePercent ?: 100}).",
                    correctionTipTr = "Harika! Bir sonraki ayete veya sureye geçebilirsiniz.",
                    sourceLabelTr = guidanceEngine.engineNameTr,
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
                lastResultWasClear = !hasMistakes,
                lastResultSummaryTr = if (!hasMistakes) {
                    "Maşallah, temiz ve doğru okudunuz! (%${scorePercent ?: 100})"
                } else {
                    "${current.mistakeCount} hata/atlama bulundu. Kırmızı kelimelere dokunup tekrar deneyebilirsiniz."
                },
                connectionStatusTr = "Tamamlandı • Yerel Kelime Takibi"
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
                analyzedByModelName = guidanceEngine.engineNameTr,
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
                analyzedByModelName = guidanceEngine.engineNameTr,
                teacherStreamText = "",
                connectionStatusTr = "Yerel Arapça takip başlatılıyor..."
            )
        }

        localSpeechEngine.start()
    }

    override fun pauseSession() {
        val snap = _session.value
        if (!snap.sessionState.isActiveCapture) return
        localSpeechEngine.pause()
        _session.update {
            it.copy(
                sessionState = RecitationSessionState.Paused,
                connectionStatusTr = "Duraklatıldı • Mikrofon Kapalı"
            )
        }
    }

    override fun resumeSession() {
        if (_session.value.sessionState != RecitationSessionState.Paused) return
        localSpeechEngine.resume()
    }

    override fun submitAyahRecording() {
        val score = _session.value.lastScorePercent
        finalizeRangeRecitation(score)
    }

    override fun retryLastFailedSegment() {
        clearError()
        startSession()
    }

    override fun stopSession(logPracticeIfEligible: Boolean) {
        val stateSnapshot = _session.value
        val elapsed = stateSnapshot.elapsedSeconds

        localSpeechEngine.stop()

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
                    notesTr = "Yerel Kur'an Takibi oturumu (${elapsed} sn, %${stateSnapshot.lastScorePercent ?: 0})"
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
        localSpeechEngine.resetError()
        _session.update { snap ->
            if (snap.sessionState is RecitationSessionState.Error) {
                snap.copy(
                    sessionState = RecitationSessionState.Idle,
                    lastErrorMessageTr = null,
                    connectionStatusTr = "Hazır • Yerel Kelime Takibi (Çevrimdışı)"
                )
            } else {
                snap.copy(dataErrorTr = null, lastErrorMessageTr = null)
            }
        }
    }

    override fun release() {
        stopSession(logPracticeIfEligible = false)
        telemetryJob?.cancel()
        transcriptJob?.cancel()
        engineStateJob?.cancel()
        surahsObserverJob?.cancel()
        cachedSurahsObserverJob?.cancel()
        guidanceJob?.cancel()
        localSpeechEngine.release()
    }
}
