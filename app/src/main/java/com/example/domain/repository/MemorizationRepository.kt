package com.example.domain.repository

import com.example.domain.engine.SpacedRepetitionConfig
import com.example.domain.engine.SpacedRepetitionOutcome
import com.example.domain.model.HifzLearningMode
import com.example.domain.model.MemorizationEntry
import com.example.domain.model.MemorizationHistoryRecord
import com.example.domain.model.MemorizationPlan
import com.example.domain.model.MemorizationStatus
import com.example.domain.model.MistakeType
import com.example.domain.model.RecallGrade
import kotlinx.coroutines.flow.Flow

interface MemorizationRepository {
    val spacedRepetitionConfig: SpacedRepetitionConfig

    fun observeAllEntries(): Flow<List<MemorizationEntry>>
    fun observeDueReviews(): Flow<List<MemorizationEntry>>
    fun observeWeakEntries(): Flow<List<MemorizationEntry>>
    fun observeEntriesForSurah(surahNumber: Int): Flow<List<MemorizationEntry>>

    suspend fun recordMemorizationReview(
        surahNumber: Int,
        ayahNumber: Int,
        surahNameTurkish: String,
        newStatus: MemorizationStatus
    )

    suspend fun recordGradedRecall(
        surahNumber: Int,
        ayahNumber: Int,
        surahNameTurkish: String,
        grade: RecallGrade,
        mistakeType: MistakeType = if (grade == RecallGrade.FORGOT) MistakeType.TEXTUAL_RECALL_ERROR else MistakeType.NONE,
        nowMillis: Long = System.currentTimeMillis()
    ): SpacedRepetitionOutcome

    suspend fun clearEntry(surahNumber: Int, ayahNumber: Int)

    // Personalized Plans
    fun observePlans(): Flow<List<MemorizationPlan>>
    suspend fun savePlan(plan: MemorizationPlan): Long
    suspend fun setPlanActive(planId: Long, isActive: Boolean)
    suspend fun deletePlan(planId: Long)

    // Memorization History
    fun observeHistory(limit: Int = 100): Flow<List<MemorizationHistoryRecord>>
    suspend fun recordHistory(record: MemorizationHistoryRecord): Long
    suspend fun seedSampleTestHistoryIfRequested()
}
