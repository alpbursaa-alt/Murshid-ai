package com.example.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.model.AppPreferences
import com.example.domain.model.DailyGoal
import com.example.domain.model.LearningSummary
import com.example.domain.repository.LearningProgressRepository
import com.example.domain.repository.QuranRepository
import com.example.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val preferences: AppPreferences = AppPreferences(),
    val dailyGoal: DailyGoal = DailyGoal(),
    val summary: LearningSummary = LearningSummary(
        todayReadingMinutes = 0,
        totalReadingMinutes = 0,
        memorizedAyahCount = 0,
        dueReviewCount = 0,
        completedTajweedCount = 0,
        totalTajweedCount = 13,
        streakDays = 0,
        weeklyPoints = emptyList(),
        recentSessions = emptyList(),
        recommendations = emptyList()
    )
)

class HomeViewModel(
    private val quranRepository: QuranRepository,
    private val learningProgressRepository: LearningProgressRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    val uiState: StateFlow<HomeUiState> = combine(
        settingsRepository.preferences,
        learningProgressRepository.observeDailyGoal(),
        learningProgressRepository.observeLearningSummary()
    ) { prefs, goal, summary ->
        HomeUiState(
            preferences = prefs,
            dailyGoal = goal,
            summary = summary
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HomeUiState()
    )

    init {
        viewModelScope.launch {
            // Prefetch surah index quietly in the background for smooth first launch
            quranRepository.refreshSurahs(force = false)
        }
    }

    fun updateDailyGoal(readingMinutes: Int, versesTarget: Int, tajweedTarget: Int) {
        viewModelScope.launch {
            learningProgressRepository.updateDailyGoal(
                DailyGoal(
                    dailyReadingMinutesTarget = readingMinutes,
                    dailyVersesMemorizeTarget = versesTarget,
                    dailyTajweedLessonsTarget = tajweedTarget
                )
            )
        }
    }
}
