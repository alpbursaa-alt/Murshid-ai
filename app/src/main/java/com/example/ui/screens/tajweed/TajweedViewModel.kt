package com.example.ui.screens.tajweed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.ArabicLettersCatalog
import com.example.domain.engine.AudioPlaybackState
import com.example.domain.engine.ReferenceAudioPlayer
import com.example.domain.model.ArabicLetterInfo
import com.example.domain.model.MakhrajZone
import com.example.domain.model.PracticeType
import com.example.domain.model.TajweedCategory
import com.example.domain.model.TajweedLevel
import com.example.domain.model.TajweedTopic
import com.example.domain.repository.LearningProgressRepository
import com.example.domain.repository.TajweedRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TajweedUiState(
    val selectedCategory: TajweedCategory = TajweedCategory.ALL,
    val selectedLevel: TajweedLevel? = null,
    val selectedZone: MakhrajZone = MakhrajZone.AL_HALQ,
    val selectedLetter: ArabicLetterInfo? = ArabicLettersCatalog.allLetters.firstOrNull(),
    val allTopics: List<TajweedTopic> = emptyList(),
    val filteredTopics: List<TajweedTopic> = emptyList(),
    val completedCount: Int = 0
)

class TajweedViewModel(
    private val tajweedRepository: TajweedRepository,
    private val learningProgressRepository: LearningProgressRepository,
    private val referenceAudioPlayer: ReferenceAudioPlayer
) : ViewModel() {

    private val _selectedCategory = MutableStateFlow(TajweedCategory.ALL)
    private val _selectedLevel = MutableStateFlow<TajweedLevel?>(null)
    private val _selectedZone = MutableStateFlow(MakhrajZone.AL_HALQ)
    private val _selectedLetter = MutableStateFlow<ArabicLetterInfo?>(ArabicLettersCatalog.allLetters.firstOrNull())

    val playbackState: StateFlow<AudioPlaybackState> = referenceAudioPlayer.playbackState

    val uiState: StateFlow<TajweedUiState> = combine(
        tajweedRepository.observeTopics(),
        _selectedCategory,
        _selectedLevel,
        _selectedZone,
        _selectedLetter
    ) { topics, category, level, zone, letter ->
        val filtered = topics.filter { topic ->
            val catMatch = category == TajweedCategory.ALL || topic.category == category
            val levelMatch = level == null || topic.level == level
            catMatch && levelMatch
        }.sortedWith(compareBy({ it.level.order }, { it.orderIndex }))

        TajweedUiState(
            selectedCategory = category,
            selectedLevel = level,
            selectedZone = zone,
            selectedLetter = letter,
            allTopics = topics,
            filteredTopics = filtered,
            completedCount = topics.count { it.isCompleted }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TajweedUiState())

    fun selectCategory(category: TajweedCategory) {
        _selectedCategory.value = category
    }

    fun selectLevel(level: TajweedLevel?) {
        _selectedLevel.value = level
    }

    fun selectZone(zone: MakhrajZone) {
        _selectedZone.value = zone
        val letters = ArabicLettersCatalog.lettersForZone(zone)
        if (letters.isNotEmpty() && _selectedLetter.value?.makhrajZone != zone) {
            _selectedLetter.value = letters.first()
        }
    }

    fun selectLetter(letter: ArabicLetterInfo) {
        _selectedLetter.value = letter
        _selectedZone.value = letter.makhrajZone
    }

    fun playReferenceAudio(url: String, keyId: Int) {
        if (url.isBlank()) return
        referenceAudioPlayer.playAyah(
            ayahGlobalNumber = keyId,
            surahNumber = 1,
            ayahNumber = keyId.coerceIn(1, 7),
            url = url
        )
    }

    fun stopAudio() {
        referenceAudioPlayer.stop()
    }

    fun incrementRepetition(topic: TajweedTopic) {
        viewModelScope.launch {
            tajweedRepository.incrementRepetitionCount(topic.id)
        }
    }

    fun submitQuizResult(topic: TajweedTopic, score: Int, totalQuestions: Int) {
        viewModelScope.launch {
            tajweedRepository.recordQuizScore(topic.id, score, totalQuestions)
            learningProgressRepository.logPracticeSession(
                type = PracticeType.TAJWEED,
                durationMinutes = 3,
                notesTr = "${topic.titleTr} kısa testi: $score / $totalQuestions"
            )
        }
    }

    fun toggleTopicCompleted(topic: TajweedTopic) {
        viewModelScope.launch {
            val newCompleted = !topic.isCompleted
            tajweedRepository.setTopicCompleted(topic.id, newCompleted)
            if (newCompleted) {
                learningProgressRepository.logPracticeSession(
                    type = PracticeType.TAJWEED,
                    durationMinutes = 5,
                    notesTr = "${topic.titleTr} dersi tamamlandı"
                )
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        referenceAudioPlayer.stop()
    }
}
