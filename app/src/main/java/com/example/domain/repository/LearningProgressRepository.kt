package com.example.domain.repository

import com.example.domain.model.DailyGoal
import com.example.domain.model.LearningSummary
import com.example.domain.model.PracticeSession
import com.example.domain.model.PracticeType
import kotlinx.coroutines.flow.Flow

interface LearningProgressRepository {
    fun observeDailyGoal(): Flow<DailyGoal>
    suspend fun updateDailyGoal(goal: DailyGoal)
    fun observeRecentSessions(limit: Int = 20): Flow<List<PracticeSession>>
    fun observeLearningSummary(): Flow<LearningSummary>
    suspend fun logPracticeSession(
        type: PracticeType,
        surahNumber: Int? = null,
        surahNameTurkish: String? = null,
        ayahRange: String? = null,
        durationMinutes: Int,
        notesTr: String? = null
    )
}
