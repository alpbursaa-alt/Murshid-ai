package com.example.domain.model

enum class PracticeType(val labelTr: String) {
    READING("Tilavet Okuma"),
    MEMORIZATION("Ezber Çalışması"),
    TAJWEED("Tecvid Dersi"),
    LIVE_MONITOR("Mikrofon Pratiği")
}

data class PracticeSession(
    val id: Long = 0,
    val type: PracticeType,
    val surahNumber: Int?,
    val surahNameTurkish: String?,
    val ayahRange: String?,
    val durationMinutes: Int,
    val notesTr: String?,
    val timestampMillis: Long
)

data class DailyGoal(
    val dailyReadingMinutesTarget: Int = 20,
    val dailyVersesMemorizeTarget: Int = 5,
    val dailyTajweedLessonsTarget: Int = 1
)

data class DailyStatPoint(
    val labelTr: String,
    val minutes: Int
)

data class WeakAreaRecommendation(
    val titleTr: String,
    val descriptionTr: String,
    val targetRoute: String,
    val priorityLabelTr: String
)

data class LearningSummary(
    val todayReadingMinutes: Int,
    val totalReadingMinutes: Int,
    val memorizedAyahCount: Int,
    val dueReviewCount: Int,
    val completedTajweedCount: Int,
    val totalTajweedCount: Int,
    val streakDays: Int,
    val weeklyPoints: List<DailyStatPoint>,
    val recentSessions: List<PracticeSession>,
    val recommendations: List<WeakAreaRecommendation>
)

enum class ThemeMode(val labelTr: String) {
    SYSTEM("Sistem"),
    LIGHT("Aydınlık"),
    DARK("Karanlık")
}

data class AppPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val showTurkishTranslation: Boolean = true,
    val arabicFontSizeSp: Float = 28f,
    val lastReadSurahNumber: Int = 1,
    val lastReadAyahNumber: Int = 1,
    val lastReadSurahNameTr: String = "Fâtiha",
    val userName: String = "",
    val hasCompletedOnboarding: Boolean = false,
    val selectedReciterId: String = QuranReciters.DEFAULT_RECITER_ID,
    val autoPlayNextAyah: Boolean = true,
    val autoAdvanceNextSurah: Boolean = false,
    val playbackSpeed: Float = 1.0f
)
