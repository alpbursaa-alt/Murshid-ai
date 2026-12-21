package com.example.data.repository

import com.example.data.local.dao.MemorizationDao
import com.example.data.local.dao.ProgressDao
import com.example.data.local.entity.DailyGoalEntity
import com.example.data.local.entity.PracticeSessionEntity
import com.example.domain.model.DailyGoal
import com.example.domain.model.DailyStatPoint
import com.example.domain.model.LearningSummary
import com.example.domain.model.MemorizationStatus
import com.example.domain.model.PracticeSession
import com.example.domain.model.PracticeType
import com.example.domain.model.WeakAreaRecommendation
import com.example.domain.repository.LearningProgressRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class LearningProgressRepositoryImpl(
    private val progressDao: ProgressDao,
    private val memorizationDao: MemorizationDao
) : LearningProgressRepository {

    override fun observeDailyGoal(): Flow<DailyGoal> =
        progressDao.observeDailyGoal().map { entity ->
            if (entity == null) {
                DailyGoal()
            } else {
                DailyGoal(
                    dailyReadingMinutesTarget = entity.dailyReadingMinutesTarget,
                    dailyVersesMemorizeTarget = entity.dailyVersesMemorizeTarget,
                    dailyTajweedLessonsTarget = entity.dailyTajweedLessonsTarget
                )
            }
        }

    override suspend fun updateDailyGoal(goal: DailyGoal) = withContext(Dispatchers.IO) {
        progressDao.upsertDailyGoal(
            DailyGoalEntity(
                id = 1,
                dailyReadingMinutesTarget = goal.dailyReadingMinutesTarget.coerceIn(5, 180),
                dailyVersesMemorizeTarget = goal.dailyVersesMemorizeTarget.coerceIn(1, 50),
                dailyTajweedLessonsTarget = goal.dailyTajweedLessonsTarget.coerceIn(1, 10)
            )
        )
    }

    override fun observeRecentSessions(limit: Int): Flow<List<PracticeSession>> =
        progressDao.observeRecentSessions(limit).map { list -> list.map { it.toDomain() } }

    override fun observeLearningSummary(): Flow<LearningSummary> = combine(
        progressDao.observeAllSessions(),
        memorizationDao.observeAll(),
        progressDao.observeTajweedProgress()
    ) { sessions, memEntries, tajweedRows ->
        val totalTajweedCount = TajweedCurriculumDataSource.allTopics.size
        val completedTajweedCount = tajweedRows.count { it.isCompleted }
        val now = System.currentTimeMillis()
        val todayStart = startOfDayMillis(now)

        val todayReadingMinutes = sessions
            .filter { it.timestampMillis >= todayStart }
            .sumOf { it.durationMinutes }

        val totalReadingMinutes = sessions.sumOf { it.durationMinutes }

        val memorizedCount = memEntries.count { it.statusName == MemorizationStatus.MEMORIZED.name }
        val dueReviewEntries = memEntries.filter {
            it.statusName != MemorizationStatus.NEW.name && it.nextReviewAtMillis <= now
        }
        val needsReviewCount = memEntries.count { it.statusName == MemorizationStatus.NEEDS_REVIEW.name }

        val weeklyPoints = buildLastSevenDays(sessions)
        val streakDays = calculateStreakDays(sessions)

        val recommendations = buildRecommendations(
            dueReviewCount = dueReviewEntries.size,
            needsReviewCount = needsReviewCount,
            completedTajweedCount = completedTajweedCount,
            totalTajweedCount = totalTajweedCount,
            todayReadingMinutes = todayReadingMinutes,
            memorizedCount = memorizedCount
        )

        LearningSummary(
            todayReadingMinutes = todayReadingMinutes,
            totalReadingMinutes = totalReadingMinutes,
            memorizedAyahCount = memorizedCount,
            dueReviewCount = dueReviewEntries.size,
            completedTajweedCount = completedTajweedCount,
            totalTajweedCount = totalTajweedCount,
            streakDays = streakDays,
            weeklyPoints = weeklyPoints,
            recentSessions = sessions.take(15).map { it.toDomain() },
            recommendations = recommendations
        )
    }

    override suspend fun logPracticeSession(
        type: PracticeType,
        surahNumber: Int?,
        surahNameTurkish: String?,
        ayahRange: String?,
        durationMinutes: Int,
        notesTr: String?
    ) = withContext(Dispatchers.IO) {
        progressDao.insertSession(
            PracticeSessionEntity(
                typeName = type.name,
                surahNumber = surahNumber,
                surahNameTurkish = surahNameTurkish,
                ayahRange = ayahRange,
                durationMinutes = durationMinutes.coerceAtLeast(1),
                notesTr = notesTr,
                timestampMillis = System.currentTimeMillis()
            )
        )
    }

    private fun buildLastSevenDays(sessions: List<PracticeSessionEntity>): List<DailyStatPoint> {
        val localeTr = Locale.forLanguageTag("tr-TR")
        val dayLabelFormat = SimpleDateFormat("EEE", localeTr)
        val points = mutableListOf<DailyStatPoint>()
        for (daysAgo in 6 downTo 0) {
            val cal = Calendar.getInstance()
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            cal.add(Calendar.DAY_OF_YEAR, -daysAgo)
            val start = cal.timeInMillis
            cal.add(Calendar.DAY_OF_YEAR, 1)
            val end = cal.timeInMillis
            val mins = sessions
                .filter { it.timestampMillis in start until end }
                .sumOf { it.durationMinutes }
            val label = dayLabelFormat.format(start).replaceFirstChar { it.uppercase(localeTr) }
                .take(3)
            points.add(DailyStatPoint(labelTr = label, minutes = mins))
        }
        return points
    }

    private fun calculateStreakDays(sessions: List<PracticeSessionEntity>): Int {
        if (sessions.isEmpty()) return 0
        val daySet = sessions.map { startOfDayMillis(it.timestampMillis) }.toSet()
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        if (!daySet.contains(cal.timeInMillis)) {
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        var streak = 0
        while (daySet.contains(cal.timeInMillis)) {
            streak++
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        return streak
    }

    private fun buildRecommendations(
        dueReviewCount: Int,
        needsReviewCount: Int,
        completedTajweedCount: Int,
        totalTajweedCount: Int,
        todayReadingMinutes: Int,
        memorizedCount: Int
    ): List<WeakAreaRecommendation> {
        val list = mutableListOf<WeakAreaRecommendation>()
        if (needsReviewCount > 0 || dueReviewCount > 0) {
            list.add(
                WeakAreaRecommendation(
                    titleTr = "Zamanı Gelen Ezber Tekrarları",
                    descriptionTr = "${dueReviewCount.coerceAtLeast(needsReviewCount)} ayet için planlı tekrar bekliyor. Kısa bir tekrar oturumu kalıcılığı artırır.",
                    targetRoute = "memorize",
                    priorityLabelTr = "Öncelikli"
                )
            )
        }
        if (completedTajweedCount < totalTajweedCount) {
            val remaining = totalTajweedCount - completedTajweedCount
            list.add(
                WeakAreaRecommendation(
                    titleTr = "Tecvid Müfredatını Tamamla",
                    descriptionTr = "Mahreç, sıfat ve sâkin nûn kurallarından $remaining konu henüz tamamlanmadı.",
                    targetRoute = "tajweed",
                    priorityLabelTr = "Öneri"
                )
            )
        }
        if (todayReadingMinutes == 0) {
            list.add(
                WeakAreaRecommendation(
                    titleTr = "Bugünkü Tilavet Oturumunu Başlat",
                    descriptionTr = "Kur'an kütüphanesinden bir sure açarak günlük okuma süreni kaydedebilirsin.",
                    targetRoute = "quran",
                    priorityLabelTr = "Günlük"
                )
            )
        }
        if (memorizedCount == 0 && needsReviewCount == 0) {
            list.add(
                WeakAreaRecommendation(
                    titleTr = "İlk Ezber Hedefini Belirle",
                    descriptionTr = "Kısa surelerden başlayarak Gizle/Göster ve Kelime Kelime modlarıyla ilk ezber kaydını oluştur.",
                    targetRoute = "memorize",
                    priorityLabelTr = "Başlangıç"
                )
            )
        }
        return list
    }

    private fun startOfDayMillis(timeMillis: Long): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = timeMillis
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    private fun PracticeSessionEntity.toDomain() = PracticeSession(
        id = id,
        type = runCatching { PracticeType.valueOf(typeName) }.getOrDefault(PracticeType.READING),
        surahNumber = surahNumber,
        surahNameTurkish = surahNameTurkish,
        ayahRange = ayahRange,
        durationMinutes = durationMinutes,
        notesTr = notesTr,
        timestampMillis = timestampMillis
    )
}
