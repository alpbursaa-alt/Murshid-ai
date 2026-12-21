package com.example.data.repository

import com.example.data.local.dao.MemorizationDao
import com.example.data.local.entity.MemorizationEntity
import com.example.data.local.entity.MemorizationHistoryEntity
import com.example.data.local.entity.MemorizationPlanEntity
import com.example.domain.engine.SpacedRepetitionConfig
import com.example.domain.engine.SpacedRepetitionEngine
import com.example.domain.engine.SpacedRepetitionOutcome
import com.example.domain.model.HifzLearningMode
import com.example.domain.model.MemorizationEntry
import com.example.domain.model.MemorizationHistoryRecord
import com.example.domain.model.MemorizationPlan
import com.example.domain.model.MemorizationStatus
import com.example.domain.model.MistakeType
import com.example.domain.model.RecallGrade
import com.example.domain.repository.MemorizationRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class MemorizationRepositoryImpl(
    private val memorizationDao: MemorizationDao,
    private val srsEngine: SpacedRepetitionEngine = SpacedRepetitionEngine()
) : MemorizationRepository {

    override val spacedRepetitionConfig: SpacedRepetitionConfig
        get() = srsEngine.config

    override fun observeAllEntries(): Flow<List<MemorizationEntry>> =
        memorizationDao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeDueReviews(): Flow<List<MemorizationEntry>> =
        memorizationDao.observeDue(System.currentTimeMillis()).map { list -> list.map { it.toDomain() } }

    override fun observeWeakEntries(): Flow<List<MemorizationEntry>> =
        memorizationDao.observeWeakEntries().map { list -> list.map { it.toDomain() } }

    override fun observeEntriesForSurah(surahNumber: Int): Flow<List<MemorizationEntry>> =
        memorizationDao.observeBySurah(surahNumber).map { list -> list.map { it.toDomain() } }

    override suspend fun recordMemorizationReview(
        surahNumber: Int,
        ayahNumber: Int,
        surahNameTurkish: String,
        newStatus: MemorizationStatus
    ) {
        val grade = when (newStatus) {
            MemorizationStatus.NEW -> RecallGrade.FORGOT
            MemorizationStatus.NEEDS_REVIEW -> RecallGrade.FORGOT
            MemorizationStatus.LEARNING -> RecallGrade.HARD
            MemorizationStatus.MEMORIZED -> RecallGrade.GOOD
        }
        recordGradedRecall(
            surahNumber = surahNumber,
            ayahNumber = ayahNumber,
            surahNameTurkish = surahNameTurkish,
            grade = grade
        )
    }

    override suspend fun recordGradedRecall(
        surahNumber: Int,
        ayahNumber: Int,
        surahNameTurkish: String,
        grade: RecallGrade,
        mistakeType: MistakeType,
        nowMillis: Long
    ): SpacedRepetitionOutcome = withContext(Dispatchers.IO) {
        val existing = memorizationDao.getEntry(surahNumber, ayahNumber)?.toDomain()
        val outcome = srsEngine.scheduleNext(
            previous = existing,
            grade = grade,
            mistakeType = mistakeType,
            nowMillis = nowMillis
        )
        memorizationDao.upsert(
            MemorizationEntity(
                surahNumber = surahNumber,
                ayahNumber = ayahNumber,
                surahNameTurkish = surahNameTurkish,
                statusName = outcome.updatedStatus.name,
                reviewCount = outcome.reviewCount,
                successfulReps = outcome.successfulReps,
                failedAttempts = outcome.failedAttempts,
                easeFactor = outcome.easeFactor,
                confidence = outcome.confidence,
                intervalDays = outcome.intervalDays,
                isWeak = outcome.isWeak,
                lastMistakeTypeName = outcome.lastMistakeType.name,
                lastReviewedAtMillis = outcome.lastReviewedAtMillis,
                nextReviewAtMillis = outcome.nextReviewAtMillis
            )
        )
        outcome
    }

    override suspend fun clearEntry(surahNumber: Int, ayahNumber: Int) =
        withContext(Dispatchers.IO) {
            memorizationDao.delete(surahNumber, ayahNumber)
        }

    override fun observePlans(): Flow<List<MemorizationPlan>> =
        memorizationDao.observePlans().map { list -> list.map { it.toDomain() } }

    override suspend fun savePlan(plan: MemorizationPlan): Long = withContext(Dispatchers.IO) {
        memorizationDao.insertPlan(
            MemorizationPlanEntity(
                id = plan.id,
                titleTr = plan.titleTr,
                surahNumber = plan.surahNumber,
                surahNameTurkish = plan.surahNameTurkish,
                startAyah = minOf(plan.startAyah, plan.endAyah),
                endAyah = maxOf(plan.startAyah, plan.endAyah),
                dailyNewAyahs = plan.dailyNewAyahs.coerceIn(1, 20),
                dailyRevisionTarget = plan.dailyRevisionTarget.coerceIn(1, 50),
                preferredModeName = plan.preferredMode.name,
                isActive = plan.isActive,
                createdAtMillis = plan.createdAtMillis,
                isSampleData = plan.isSampleData
            )
        )
    }

    override suspend fun setPlanActive(planId: Long, isActive: Boolean) =
        withContext(Dispatchers.IO) {
            memorizationDao.setPlanActive(planId, isActive)
        }

    override suspend fun deletePlan(planId: Long) = withContext(Dispatchers.IO) {
        memorizationDao.deletePlan(planId)
    }

    override fun observeHistory(limit: Int): Flow<List<MemorizationHistoryRecord>> =
        memorizationDao.observeHistory(limit).map { list -> list.map { it.toDomain() } }

    override suspend fun recordHistory(record: MemorizationHistoryRecord): Long =
        withContext(Dispatchers.IO) {
            memorizationDao.insertHistory(
                MemorizationHistoryEntity(
                    id = record.id,
                    surahNumber = record.surahNumber,
                    surahNameTurkish = record.surahNameTurkish,
                    startAyah = record.startAyah,
                    endAyah = record.endAyah,
                    sessionTypeLabelTr = record.sessionTypeLabelTr,
                    learningModeName = record.learningMode.name,
                    totalItems = record.totalItems,
                    correctCount = record.correctCount,
                    textualMistakeCount = record.textualMistakeCount,
                    uncertainPronunciationCount = record.uncertainPronunciationCount,
                    accuracyPercent = record.accuracyPercent,
                    durationSeconds = record.durationSeconds,
                    notesTr = record.notesTr,
                    timestampMillis = record.timestampMillis,
                    isSampleData = record.isSampleData
                )
            )
        }

    /**
     * Explicit, clearly-labeled sample test records triggered only when user opts in to preview UI.
     */
    override suspend fun seedSampleTestHistoryIfRequested() = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val day = 24L * 60L * 60L * 1000L
        savePlan(
            MemorizationPlan(
                titleTr = "[TEST] Fâtiha Haftalık Pekiştirme",
                surahNumber = 1,
                surahNameTurkish = "Fâtiha",
                startAyah = 1,
                endAyah = 7,
                dailyNewAyahs = 2,
                dailyRevisionTarget = 5,
                preferredMode = HifzLearningMode.RECALL,
                isActive = true,
                createdAtMillis = now - 2 * day,
                isSampleData = true
            )
        )
        recordHistory(
            MemorizationHistoryRecord(
                surahNumber = 1,
                surahNameTurkish = "Fâtiha",
                startAyah = 1,
                endAyah = 4,
                sessionTypeLabelTr = "Gizli Ayet Testi",
                learningMode = HifzLearningMode.RECALL,
                totalItems = 4,
                correctCount = 3,
                textualMistakeCount = 1,
                uncertainPronunciationCount = 0,
                accuracyPercent = 75,
                durationSeconds = 210,
                notesTr = "Örnek test kaydı (gerçek kullanıcı oturumu değildir).",
                timestampMillis = now - day,
                isSampleData = true
            )
        )
        recordHistory(
            MemorizationHistoryRecord(
                surahNumber = 1,
                surahNameTurkish = "Fâtiha",
                startAyah = 5,
                endAyah = 7,
                sessionTypeLabelTr = "Kelime Tamamlama",
                learningMode = HifzLearningMode.REPETITION,
                totalItems = 5,
                correctCount = 4,
                textualMistakeCount = 0,
                uncertainPronunciationCount = 1,
                accuracyPercent = 80,
                durationSeconds = 180,
                notesTr = "Örnek test kaydı: 1 belirsiz telaffuz notu.",
                timestampMillis = now - 2 * day,
                isSampleData = true
            )
        )
        Unit
    }

    private fun MemorizationEntity.toDomain() = MemorizationEntry(
        surahNumber = surahNumber,
        ayahNumber = ayahNumber,
        surahNameTurkish = surahNameTurkish,
        status = runCatching { MemorizationStatus.valueOf(statusName) }.getOrDefault(MemorizationStatus.NEW),
        reviewCount = reviewCount,
        successfulReps = successfulReps,
        failedAttempts = failedAttempts,
        easeFactor = easeFactor,
        confidence = confidence,
        intervalDays = intervalDays,
        isWeak = isWeak,
        lastMistakeType = runCatching { MistakeType.valueOf(lastMistakeTypeName) }.getOrDefault(MistakeType.NONE),
        lastReviewedAtMillis = lastReviewedAtMillis,
        nextReviewAtMillis = nextReviewAtMillis
    )

    private fun MemorizationPlanEntity.toDomain() = MemorizationPlan(
        id = id,
        titleTr = titleTr,
        surahNumber = surahNumber,
        surahNameTurkish = surahNameTurkish,
        startAyah = startAyah,
        endAyah = endAyah,
        dailyNewAyahs = dailyNewAyahs,
        dailyRevisionTarget = dailyRevisionTarget,
        preferredMode = runCatching { HifzLearningMode.valueOf(preferredModeName) }.getOrDefault(HifzLearningMode.RECALL),
        isActive = isActive,
        createdAtMillis = createdAtMillis,
        isSampleData = isSampleData
    )

    private fun MemorizationHistoryEntity.toDomain() = MemorizationHistoryRecord(
        id = id,
        surahNumber = surahNumber,
        surahNameTurkish = surahNameTurkish,
        startAyah = startAyah,
        endAyah = endAyah,
        sessionTypeLabelTr = sessionTypeLabelTr,
        learningMode = runCatching { HifzLearningMode.valueOf(learningModeName) }.getOrDefault(HifzLearningMode.RECALL),
        totalItems = totalItems,
        correctCount = correctCount,
        textualMistakeCount = textualMistakeCount,
        uncertainPronunciationCount = uncertainPronunciationCount,
        accuracyPercent = accuracyPercent,
        durationSeconds = durationSeconds,
        notesTr = notesTr,
        timestampMillis = timestampMillis,
        isSampleData = isSampleData
    )
}
