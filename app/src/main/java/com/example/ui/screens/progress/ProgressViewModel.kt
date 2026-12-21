package com.example.ui.screens.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.model.DailyGoal
import com.example.domain.model.LearningSummary
import com.example.domain.repository.LearningProgressRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class ProgressUiState(
    val goal: DailyGoal = DailyGoal(),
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

class ProgressViewModel(
    learningProgressRepository: LearningProgressRepository
) : ViewModel() {
    val uiState: StateFlow<ProgressUiState> = combine(
        learningProgressRepository.observeDailyGoal(),
        learningProgressRepository.observeLearningSummary()
    ) { goal, summary ->
        ProgressUiState(goal = goal, summary = summary)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ProgressUiState()
    )
}
