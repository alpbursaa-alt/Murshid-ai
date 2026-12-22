package com.example.ui.screens.memorization

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.engine.AudioPlaybackState
import com.example.domain.engine.HifzExerciseGenerator
import com.example.domain.engine.ReferenceAudioPlayer
import com.example.domain.engine.SpacedRepetitionEngine
import com.example.domain.model.Ayah
import com.example.domain.model.DataResult
import com.example.domain.model.HifzLearningMode
import com.example.domain.model.HifzSubScreen
import com.example.domain.model.HintStage
import com.example.domain.model.MemorizationEntry
import com.example.domain.model.MemorizationHistoryRecord
import com.example.domain.model.MemorizationMode
import com.example.domain.model.MemorizationPlan
import com.example.domain.model.MemorizationStatus
import com.example.domain.model.MistakeType
import com.example.domain.model.PracticeType
import com.example.domain.model.RandomTestQuestion
import com.example.domain.model.RecallGrade
import com.example.domain.model.RevisionCalendarDay
import com.example.domain.model.Surah
import com.example.domain.model.WordBlankQuestion
import com.example.domain.repository.LearningProgressRepository
import com.example.domain.repository.MemorizationRepository
import com.example.domain.repository.QuranRepository
import com.example.domain.repository.SettingsRepository
import com.example.domain.model.QuranReciters
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

data class MemorizationUiState(
    val activeSubScreen: HifzSubScreen = HifzSubScreen.DASHBOARD,
    val selectedSurahNumber: Int = 1,
    val selectedSurahNameTr: String = "Fâtiha",
    val startAyah: Int = 1,
    val endAyah: Int = 7,
    val allSurahAyahs: List<Ayah> = emptyList(),
    val rangeAyahs: List<Ayah> = emptyList(),
    val currentAyahIndex: Int = 0,
    val mode: MemorizationMode = MemorizationMode.HIDE_REVEAL,
    val learningMode: HifzLearningMode = HifzLearningMode.RECALL,
    val repetitionCount: Int = 0,
    val repetitionTarget: Int = 5,
    val hintStage: HintStage = HintStage.HIDDEN,
    val showTranslationHint: Boolean = false,
    val hiddenWordIndices: Set<Int> = emptySet(),
    val isWordMaskActive: Boolean = false,
    val isVerseRevealed: Boolean = false,
    val revealedWordCount: Int = 1,
    val selectedMistakeType: MistakeType = MistakeType.NONE,
    val wordQuestion: WordBlankQuestion? = null,
    val randomQuestion: RandomTestQuestion? = null,
    val isTransitionTestMode: Boolean = false,
    val isRandomAnswerRevealed: Boolean = false,
    val weakOnlyFilter: Boolean = false,
    val sessionStartedAtMillis: Long = System.currentTimeMillis(),
    val sessionTotalCount: Int = 0,
    val sessionCorrectCount: Int = 0,
    val sessionTextualMistakeCount: Int = 0,
    val sessionUncertainPronunciationCount: Int = 0,
    val selectedCalendarDayOffset: Int = 0, // 0 = today
    val isOfflineLocalMode: Boolean = true,
    val isLoading: Boolean = false,
    val errorTr: String? = null,
    val feedbackMessageTr: String? = null
) {
    val currentAyah: Ayah?
        get() = rangeAyahs.getOrNull(currentAyahIndex)

    val sessionAccuracyPercent: Int
        get() = if (sessionTotalCount == 0) 0 else ((sessionCorrectCount.toFloat() / sessionTotalCount) * 100f).toInt()
}

class MemorizationViewModel(
    private val quranRepository: QuranRepository,
    private val memorizationRepository: MemorizationRepository,
    private val learningProgressRepository: LearningProgressRepository,
    private val referenceAudioPlayer: ReferenceAudioPlayer,
    private val srsEngine: SpacedRepetitionEngine = SpacedRepetitionEngine(),
    private val settingsRepository: SettingsRepository? = null
) : ViewModel() {

    val surahs: StateFlow<List<Surah>> = quranRepository.observeSurahs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allEntries: StateFlow<List<MemorizationEntry>> = memorizationRepository.observeAllEntries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dueReviews: StateFlow<List<MemorizationEntry>> = memorizationRepository.observeDueReviews()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val weakEntries: StateFlow<List<MemorizationEntry>> = memorizationRepository.observeWeakEntries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val plans: StateFlow<List<MemorizationPlan>> = memorizationRepository.observePlans()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val history: StateFlow<List<MemorizationHistoryRecord>> = memorizationRepository.observeHistory(100)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val calendarDays: StateFlow<List<RevisionCalendarDay>> = combine(allEntries, history) { entries, logs ->
        buildRevisionCalendar(entries, logs)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playbackState: StateFlow<AudioPlaybackState> = referenceAudioPlayer.playbackState

    private val _uiState = MutableStateFlow(MemorizationUiState())
    val uiState: StateFlow<MemorizationUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            // Ensure verified Al-Fatiha test dataset exists locally for offline-first Hifz sessions.
            val localFatiha = quranRepository.observeAyahs(1).first()
            if (localFatiha.size < 7) {
                quranRepository.importBundledTestDataset()
            }
            loadSurahRangeOfflineFirst(surahNumber = 1, surahNameTr = "Fâtiha", startAyah = 1, endAyah = 7)
        }
    }

    fun navigateTo(subScreen: HifzSubScreen) {
        referenceAudioPlayer.stop()
        val current = _uiState.value
        _uiState.value = current.copy(activeSubScreen = subScreen, errorTr = null)

        when (subScreen) {
            HifzSubScreen.WORD_COMPLETION -> if (current.wordQuestion == null) generateNextWordQuestion()
            HifzSubScreen.RANDOM_AYAH_TEST -> if (current.randomQuestion == null) generateNextRandomQuestion(current.isTransitionTestMode)
            HifzSubScreen.HIDDEN_TEST -> resetVerseRevealState()
            else -> Unit
        }
    }

    fun navigateBackToDashboard() {
        referenceAudioPlayer.stop()
        _uiState.value = _uiState.value.copy(activeSubScreen = HifzSubScreen.DASHBOARD)
    }

    fun loadSurahRangeOfflineFirst(
        surahNumber: Int,
        surahNameTr: String,
        startAyah: Int = 1,
        endAyah: Int = 7,
        targetSubScreen: HifzSubScreen? = null,
        initialAyahNumber: Int? = null,
        learningMode: HifzLearningMode? = null
    ) {
        viewModelScope.launch {
            referenceAudioPlayer.stop()
            _uiState.value = _uiState.value.copy(isLoading = true, errorTr = null)

            // 1. Always check verified local Room DB first for offline readiness
            var localAyahs = quranRepository.observeAyahs(surahNumber).first()
            var isOffline = true

            // 2. If not cached locally yet, attempt read-only verified API fetch
            if (localAyahs.isEmpty()) {
                when (val result = quranRepository.loadSurahAyahs(surahNumber)) {
                    is DataResult.Success -> {
                        localAyahs = result.data
                        isOffline = result.isFromCache
                    }
                    is DataResult.Error -> {
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            errorTr = "Bu sure yerel veritabanında bulunamadı. Çevrimdışı çalışma için doğrulanmış Fâtiha veri setini kullanabilir veya Kur'an Kütüphanesinden JSON içe aktarabilirsiniz."
                        )
                        return@launch
                    }
                }
            }

            if (localAyahs.isEmpty()) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorTr = "Seçilen sure için doğrulanmış ayet verisi bulunamadı."
                )
                return@launch
            }

            val maxAyah = localAyahs.maxOf { it.numberInSurah }
            val safeStart = startAyah.coerceIn(1, maxAyah)
            val safeEnd = endAyah.coerceIn(safeStart, maxAyah)
            val filtered = HifzExerciseGenerator.filterAyahRange(localAyahs, safeStart, safeEnd)
            val idx = if (initialAyahNumber != null) {
                filtered.indexOfFirst { it.numberInSurah == initialAyahNumber }.coerceAtLeast(0)
            } else 0

            _uiState.value = _uiState.value.copy(
                selectedSurahNumber = surahNumber,
                selectedSurahNameTr = surahNameTr,
                startAyah = safeStart,
                endAyah = safeEnd,
                allSurahAyahs = localAyahs,
                rangeAyahs = filtered,
                currentAyahIndex = idx,
                learningMode = learningMode ?: _uiState.value.learningMode,
                isOfflineLocalMode = isOffline,
                isLoading = false,
                errorTr = null,
                activeSubScreen = targetSubScreen ?: _uiState.value.activeSubScreen,
                hintStage = HintStage.HIDDEN,
                isVerseRevealed = false,
                showTranslationHint = false,
                hiddenWordIndices = emptySet(),
                isWordMaskActive = false,
                repetitionCount = 0,
                wordQuestion = null,
                randomQuestion = null,
                sessionStartedAtMillis = System.currentTimeMillis()
            )

            if (targetSubScreen == HifzSubScreen.WORD_COMPLETION) generateNextWordQuestion()
            if (targetSubScreen == HifzSubScreen.RANDOM_AYAH_TEST) generateNextRandomQuestion(_uiState.value.isTransitionTestMode)
        }
    }

    fun updateAyahRange(startAyah: Int, endAyah: Int) {
        val state = _uiState.value
        val maxAyah = state.allSurahAyahs.maxOfOrNull { it.numberInSurah } ?: 7
        val safeStart = startAyah.coerceIn(1, maxAyah)
        val safeEnd = endAyah.coerceIn(safeStart, maxAyah)
        val filtered = HifzExerciseGenerator.filterAyahRange(state.allSurahAyahs, safeStart, safeEnd)
        _uiState.value = state.copy(
            startAyah = safeStart,
            endAyah = safeEnd,
            rangeAyahs = filtered,
            currentAyahIndex = 0,
            hintStage = HintStage.HIDDEN,
            isVerseRevealed = false,
            hiddenWordIndices = emptySet(),
            wordQuestion = null,
            randomQuestion = null
        )
    }

    fun setLearningMode(mode: HifzLearningMode) {
        _uiState.value = _uiState.value.copy(
            learningMode = mode,
            hintStage = if (mode == HifzLearningMode.READING || mode == HifzLearningMode.LISTENING) {
                HintStage.FULL_TEXT
            } else {
                HintStage.HIDDEN
            },
            isVerseRevealed = mode == HifzLearningMode.READING || mode == HifzLearningMode.LISTENING,
            repetitionCount = 0
        )
    }

    fun incrementRepetition() {
        val s = _uiState.value
        _uiState.value = s.copy(repetitionCount = s.repetitionCount + 1)
    }

    fun setRepetitionTarget(target: Int) {
        _uiState.value = _uiState.value.copy(repetitionTarget = target.coerceIn(1, 20), repetitionCount = 0)
    }

    fun advanceHintStage() {
        val current = _uiState.value.hintStage
        val next = when (current) {
            HintStage.HIDDEN -> HintStage.FIRST_WORD
            HintStage.FIRST_WORD -> HintStage.HALF_VERSE
            HintStage.HALF_VERSE -> HintStage.FULL_TEXT
            HintStage.FULL_TEXT -> HintStage.HIDDEN
        }
        _uiState.value = _uiState.value.copy(
            hintStage = next,
            isVerseRevealed = next == HintStage.FULL_TEXT
        )
    }

    fun toggleFullVerseReveal() {
        val revealed = !_uiState.value.isVerseRevealed
        _uiState.value = _uiState.value.copy(
            isVerseRevealed = revealed,
            hintStage = if (revealed) HintStage.FULL_TEXT else HintStage.HIDDEN
        )
    }

    fun toggleTranslationHint() {
        _uiState.value = _uiState.value.copy(showTranslationHint = !_uiState.value.showTranslationHint)
    }

    fun toggleWordMaskMode() {
        val s = _uiState.value
        val ayah = s.currentAyah ?: return
        if (s.isWordMaskActive) {
            _uiState.value = s.copy(isWordMaskActive = false, hiddenWordIndices = emptySet())
        } else {
            val alternateIndices = ayah.wordsArabic.indices.filter { it % 2 == 1 }.toSet()
            _uiState.value = s.copy(
                isWordMaskActive = true,
                hiddenWordIndices = alternateIndices,
                hintStage = HintStage.FULL_TEXT,
                isVerseRevealed = true
            )
        }
    }

    fun toggleSingleWordHidden(index: Int) {
        val s = _uiState.value
        val next = s.hiddenWordIndices.toMutableSet()
        if (!next.add(index)) next.remove(index)
        _uiState.value = s.copy(hiddenWordIndices = next, isWordMaskActive = true)
    }

    fun revealAllHiddenWords() {
        _uiState.value = _uiState.value.copy(hiddenWordIndices = emptySet())
    }

    fun setSelectedMistakeType(type: MistakeType) {
        _uiState.value = _uiState.value.copy(selectedMistakeType = type)
    }

    fun toggleWeakOnlyFilter() {
        _uiState.value = _uiState.value.copy(weakOnlyFilter = !_uiState.value.weakOnlyFilter)
    }

    fun nextAyah() {
        val s = _uiState.value
        if (s.currentAyahIndex < s.rangeAyahs.lastIndex) {
            referenceAudioPlayer.stop()
            _uiState.value = s.copy(
                currentAyahIndex = s.currentAyahIndex + 1,
                hintStage = if (s.learningMode == HifzLearningMode.RECALL) HintStage.HIDDEN else HintStage.FULL_TEXT,
                isVerseRevealed = s.learningMode != HifzLearningMode.RECALL,
                hiddenWordIndices = emptySet(),
                isWordMaskActive = false,
                showTranslationHint = false,
                repetitionCount = 0,
                selectedMistakeType = MistakeType.NONE
            )
        }
    }

    fun previousAyah() {
        val s = _uiState.value
        if (s.currentAyahIndex > 0) {
            referenceAudioPlayer.stop()
            _uiState.value = s.copy(
                currentAyahIndex = s.currentAyahIndex - 1,
                hintStage = if (s.learningMode == HifzLearningMode.RECALL) HintStage.HIDDEN else HintStage.FULL_TEXT,
                isVerseRevealed = s.learningMode != HifzLearningMode.RECALL,
                hiddenWordIndices = emptySet(),
                isWordMaskActive = false,
                showTranslationHint = false,
                repetitionCount = 0,
                selectedMistakeType = MistakeType.NONE
            )
        }
    }

    fun submitRecallGrade(grade: RecallGrade, explicitMistakeType: MistakeType? = null) {
        val s = _uiState.value
        val ayah = s.currentAyah ?: return
        val mistakeType = explicitMistakeType ?: when {
            grade == RecallGrade.FORGOT -> MistakeType.TEXTUAL_RECALL_ERROR
            s.selectedMistakeType != MistakeType.NONE -> s.selectedMistakeType
            else -> MistakeType.NONE
        }

        viewModelScope.launch {
            val outcome = memorizationRepository.recordGradedRecall(
                surahNumber = ayah.surahNumber,
                ayahNumber = ayah.numberInSurah,
                surahNameTurkish = s.selectedSurahNameTr,
                grade = grade,
                mistakeType = mistakeType
            )

            val isCorrect = grade != RecallGrade.FORGOT && mistakeType != MistakeType.TEXTUAL_RECALL_ERROR
            val updatedTotal = s.sessionTotalCount + 1
            val updatedCorrect = s.sessionCorrectCount + if (isCorrect) 1 else 0
            val updatedTextual = s.sessionTextualMistakeCount + if (mistakeType == MistakeType.TEXTUAL_RECALL_ERROR) 1 else 0
            val updatedUncertain = s.sessionUncertainPronunciationCount + if (mistakeType == MistakeType.UNCERTAIN_PRONUNCIATION) 1 else 0

            _uiState.value = _uiState.value.copy(
                sessionTotalCount = updatedTotal,
                sessionCorrectCount = updatedCorrect,
                sessionTextualMistakeCount = updatedTextual,
                sessionUncertainPronunciationCount = updatedUncertain,
                selectedMistakeType = MistakeType.NONE,
                feedbackMessageTr = "${s.selectedSurahNameTr} ${ayah.numberInSurah}. ayet kaydedildi — ${srsEngine.explainNextScheduleTr(outcome)}"
            )
        }
    }

    fun saveSessionSummaryToHistory(sessionTypeLabelTr: String) {
        val s = _uiState.value
        if (s.sessionTotalCount == 0) {
            _uiState.value = s.copy(feedbackMessageTr = "Kaydetmek için en az bir ayet değerlendirin.")
            return
        }
        val elapsedSec = ((System.currentTimeMillis() - s.sessionStartedAtMillis) / 1000L).toInt().coerceAtLeast(10)
        viewModelScope.launch {
            memorizationRepository.recordHistory(
                MemorizationHistoryRecord(
                    surahNumber = s.selectedSurahNumber,
                    surahNameTurkish = s.selectedSurahNameTr,
                    startAyah = s.startAyah,
                    endAyah = s.endAyah,
                    sessionTypeLabelTr = sessionTypeLabelTr,
                    learningMode = s.learningMode,
                    totalItems = s.sessionTotalCount,
                    correctCount = s.sessionCorrectCount,
                    textualMistakeCount = s.sessionTextualMistakeCount,
                    uncertainPronunciationCount = s.sessionUncertainPronunciationCount,
                    accuracyPercent = s.sessionAccuracyPercent,
                    durationSeconds = elapsedSec,
                    notesTr = "${s.sessionTextualMistakeCount} metin hatası, ${s.sessionUncertainPronunciationCount} belirsiz telaffuz notu."
                )
            )
            learningProgressRepository.logPracticeSession(
                type = PracticeType.MEMORIZATION,
                surahNumber = s.selectedSurahNumber,
                surahNameTurkish = s.selectedSurahNameTr,
                ayahRange = "${s.startAyah}-${s.endAyah}",
                durationMinutes = ((elapsedSec + 59) / 60).coerceAtLeast(1),
                notesTr = "Hıfz Koçu: $sessionTypeLabelTr (%${s.sessionAccuracyPercent})"
            )
            _uiState.value = _uiState.value.copy(
                sessionTotalCount = 0,
                sessionCorrectCount = 0,
                sessionTextualMistakeCount = 0,
                sessionUncertainPronunciationCount = 0,
                sessionStartedAtMillis = System.currentTimeMillis(),
                feedbackMessageTr = "Oturum özeti ezber geçmişine kaydedildi."
            )
        }
    }

    // Word Completion Exercise
    fun generateNextWordQuestion() {
        val s = _uiState.value
        val target = s.currentAyah ?: s.rangeAyahs.firstOrNull() ?: return
        val q = HifzExerciseGenerator.createWordCompletionQuestion(
            targetAyah = target,
            distractorPoolAyahs = s.allSurahAyahs.ifEmpty { s.rangeAyahs },
            optionCount = 4
        )
        _uiState.value = s.copy(wordQuestion = q)
    }

    fun selectWordCompletionOption(option: String) {
        val s = _uiState.value
        val q = s.wordQuestion ?: return
        if (q.selectedOption != null) return
        val isCorrect = option == q.correctWord
        val mistake = if (isCorrect) MistakeType.NONE else MistakeType.TEXTUAL_RECALL_ERROR

        _uiState.value = s.copy(
            wordQuestion = q.copy(selectedOption = option, isCorrect = isCorrect),
            sessionTotalCount = s.sessionTotalCount + 1,
            sessionCorrectCount = s.sessionCorrectCount + if (isCorrect) 1 else 0,
            sessionTextualMistakeCount = s.sessionTextualMistakeCount + if (isCorrect) 0 else 1
        )

        viewModelScope.launch {
            memorizationRepository.recordGradedRecall(
                surahNumber = q.ayah.surahNumber,
                ayahNumber = q.ayah.numberInSurah,
                surahNameTurkish = s.selectedSurahNameTr,
                grade = if (isCorrect) RecallGrade.GOOD else RecallGrade.FORGOT,
                mistakeType = mistake
            )
        }
    }

    fun nextWordQuestionAyah() {
        val s = _uiState.value
        if (s.rangeAyahs.isEmpty()) return
        val nextIdx = (s.currentAyahIndex + 1) % s.rangeAyahs.size
        _uiState.value = s.copy(currentAyahIndex = nextIdx)
        generateNextWordQuestion()
    }

    // Random Ayah & Consecutive Transition Test
    fun setTransitionTestMode(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(isTransitionTestMode = enabled, isRandomAnswerRevealed = false)
        generateNextRandomQuestion(enabled)
    }

    fun generateNextRandomQuestion(isTransitionMode: Boolean = _uiState.value.isTransitionTestMode) {
        val s = _uiState.value
        val q = HifzExerciseGenerator.createRandomAyahQuestion(
            rangeAyahs = s.rangeAyahs.ifEmpty { s.allSurahAyahs },
            isTransitionMode = isTransitionMode,
            excludeAyahNumber = s.randomQuestion?.promptAyah?.numberInSurah
        )
        _uiState.value = s.copy(randomQuestion = q, isRandomAnswerRevealed = false)
    }

    fun revealRandomAnswer() {
        _uiState.value = _uiState.value.copy(isRandomAnswerRevealed = true)
    }

    fun gradeRandomQuestion(grade: RecallGrade) {
        val s = _uiState.value
        val q = s.randomQuestion ?: return
        val target = q.targetNextAyah ?: q.promptAyah
        val mistake = if (grade == RecallGrade.FORGOT) MistakeType.TEXTUAL_RECALL_ERROR else MistakeType.NONE
        val isCorrect = grade != RecallGrade.FORGOT

        viewModelScope.launch {
            memorizationRepository.recordGradedRecall(
                surahNumber = target.surahNumber,
                ayahNumber = target.numberInSurah,
                surahNameTurkish = s.selectedSurahNameTr,
                grade = grade,
                mistakeType = mistake
            )
            memorizationRepository.recordHistory(
                MemorizationHistoryRecord(
                    surahNumber = target.surahNumber,
                    surahNameTurkish = s.selectedSurahNameTr,
                    startAyah = q.promptAyah.numberInSurah,
                    endAyah = target.numberInSurah,
                    sessionTypeLabelTr = if (q.isTransitionMode) "Ayet Geçiş Testi" else "Rastgele Ayet Devam",
                    learningMode = HifzLearningMode.RECALL,
                    totalItems = 1,
                    correctCount = if (isCorrect) 1 else 0,
                    textualMistakeCount = if (isCorrect) 0 else 1,
                    uncertainPronunciationCount = 0,
                    accuracyPercent = if (isCorrect) 100 else 0,
                    durationSeconds = 30
                )
            )
            _uiState.value = _uiState.value.copy(
                feedbackMessageTr = "Sonuç kaydedildi (${grade.labelTr}). Yeni ayet hazır."
            )
            generateNextRandomQuestion(s.isTransitionTestMode)
        }
    }

    // Personalized Plans
    fun createPlan(
        titleTr: String,
        surahNumber: Int,
        surahNameTr: String,
        startAyah: Int,
        endAyah: Int,
        dailyNewAyahs: Int,
        dailyRevisionTarget: Int,
        preferredMode: HifzLearningMode
    ) {
        viewModelScope.launch {
            memorizationRepository.savePlan(
                MemorizationPlan(
                    titleTr = titleTr.ifBlank { "$surahNameTr ($startAyah–$endAyah) Planı" },
                    surahNumber = surahNumber,
                    surahNameTurkish = surahNameTr,
                    startAyah = startAyah,
                    endAyah = endAyah,
                    dailyNewAyahs = dailyNewAyahs,
                    dailyRevisionTarget = dailyRevisionTarget,
                    preferredMode = preferredMode,
                    isActive = true
                )
            )
            _uiState.value = _uiState.value.copy(feedbackMessageTr = "Kişisel ezber planı kaydedildi.")
        }
    }

    fun togglePlanActive(plan: MemorizationPlan) {
        viewModelScope.launch {
            memorizationRepository.setPlanActive(plan.id, !plan.isActive)
        }
    }

    fun deletePlan(planId: Long) {
        viewModelScope.launch {
            memorizationRepository.deletePlan(planId)
        }
    }

    fun startPlanSession(plan: MemorizationPlan) {
        loadSurahRangeOfflineFirst(
            surahNumber = plan.surahNumber,
            surahNameTr = plan.surahNameTurkish,
            startAyah = plan.startAyah,
            endAyah = plan.endAyah,
            targetSubScreen = HifzSubScreen.HIDDEN_TEST,
            learningMode = plan.preferredMode
        )
    }

    fun selectCalendarDay(offset: Int) {
        _uiState.value = _uiState.value.copy(selectedCalendarDayOffset = offset)
    }

    fun seedSampleTestData() {
        viewModelScope.launch {
            memorizationRepository.seedSampleTestHistoryIfRequested()
            _uiState.value = _uiState.value.copy(
                feedbackMessageTr = "[TEST] Örnek plan ve geçmiş kayıtları eklendi."
            )
        }
    }

    fun playReferenceAudio(ayah: Ayah? = _uiState.value.currentAyah) {
        val target = ayah ?: return
        viewModelScope.launch {
            val reciterId = runCatching {
                settingsRepository?.preferences?.first()?.selectedReciterId
            }.getOrNull()
            val reciter = QuranReciters.byId(reciterId)
            val url = reciter.buildAyahAudioUrl(target.surahNumber, target.numberInSurah)
            referenceAudioPlayer.playAyah(target.globalNumber, target.surahNumber, target.numberInSurah, url)
        }
    }

    fun clearMessage() {
        _uiState.value = _uiState.value.copy(feedbackMessageTr = null)
    }

    private fun resetVerseRevealState() {
        _uiState.value = _uiState.value.copy(
            hintStage = HintStage.HIDDEN,
            isVerseRevealed = false,
            showTranslationHint = false,
            hiddenWordIndices = emptySet(),
            isWordMaskActive = false
        )
    }

    private fun buildRevisionCalendar(
        entries: List<MemorizationEntry>,
        historyRecords: List<MemorizationHistoryRecord>
    ): List<RevisionCalendarDay> {
        val dayMillis = 24L * 60L * 60L * 1000L
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val todayStart = cal.timeInMillis
        val turkishDays = arrayOf("Paz", "Pzt", "Sal", "Çar", "Per", "Cum", "Cmt")

        return (-3..10).map { offset ->
            val dayStart = todayStart + (offset * dayMillis)
            val dayEnd = dayStart + dayMillis
            val c = Calendar.getInstance().apply { timeInMillis = dayStart }
            val scheduled = entries.count {
                it.status != MemorizationStatus.NEW && it.nextReviewAtMillis in dayStart until dayEnd
            }
            val weakDue = entries.count {
                it.isWeak && it.nextReviewAtMillis in dayStart until dayEnd
            }
            val completed = historyRecords.count { it.timestampMillis in dayStart until dayEnd }
            RevisionCalendarDay(
                epochDay = offset.toLong(),
                dayOfMonth = c.get(Calendar.DAY_OF_MONTH),
                dayLabelTr = turkishDays[(c.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)],
                scheduledCount = scheduled,
                completedCount = completed,
                weakDueCount = weakDue,
                isToday = offset == 0
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        referenceAudioPlayer.stop()
    }
}
