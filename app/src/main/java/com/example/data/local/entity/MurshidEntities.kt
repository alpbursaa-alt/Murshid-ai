package com.example.data.local.entity

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(tableName = "surahs")
data class SurahEntity(
    @PrimaryKey val number: Int,
    val nameArabic: String,
    val nameTurkish: String,
    val nameTransliteration: String,
    val meaningTurkish: String,
    val revelationType: String,
    val ayahCount: Int,
    val startJuz: Int = 1
)

@Entity(
    tableName = "ayahs",
    primaryKeys = ["surahNumber", "numberInSurah"],
    foreignKeys = [
        ForeignKey(
            entity = SurahEntity::class,
            parentColumns = ["number"],
            childColumns = ["surahNumber"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["globalNumber"], unique = true),
        Index(value = ["surahNumber"]),
        Index(value = ["juzNumber"]),
        Index(value = ["hizbNumber"])
    ]
)
data class AyahEntity(
    val globalNumber: Int,
    val surahNumber: Int,
    val numberInSurah: Int,
    val textArabicUthmani: String,
    val translationTurkish: String,
    val audioUrl: String?,
    val juzNumber: Int,
    val hizbQuarterNumber: Int? = null,
    val hizbNumber: Int? = null,
    val pageNumber: Int
)

@Entity(
    tableName = "quran_words",
    primaryKeys = ["surahNumber", "ayahNumber", "wordIndex"],
    foreignKeys = [
        ForeignKey(
            entity = AyahEntity::class,
            parentColumns = ["surahNumber", "numberInSurah"],
            childColumns = ["surahNumber", "ayahNumber"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["globalWordIndex"]),
        Index(value = ["surahNumber", "ayahNumber"])
    ]
)
data class QuranWordEntity(
    val globalWordIndex: Int,
    val surahNumber: Int,
    val ayahNumber: Int,
    val wordIndex: Int,
    val textArabicUthmani: String,
    val charStartInAyah: Int,
    val charEndInAyah: Int
)

@Entity(
    tableName = "tajweed_rules",
    indices = [Index(value = ["ruleCode"], unique = true)]
)
data class TajweedRuleEntity(
    @PrimaryKey val ruleCode: String,
    val ruleNameTr: String,
    val ruleNameArabic: String,
    val categoryName: String,
    val shortDescriptionTr: String,
    val verifiedSource: String,
    val isCanonicalRule: Boolean = true
)

@Entity(
    tableName = "tajweed_annotations",
    foreignKeys = [
        ForeignKey(
            entity = QuranWordEntity::class,
            parentColumns = ["surahNumber", "ayahNumber", "wordIndex"],
            childColumns = ["surahNumber", "ayahNumber", "wordIndex"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TajweedRuleEntity::class,
            parentColumns = ["ruleCode"],
            childColumns = ["ruleCode"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["surahNumber", "ayahNumber", "wordIndex"]),
        Index(value = ["ruleCode"]),
        Index(value = ["isVerified"])
    ]
)
data class TajweedAnnotationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val surahNumber: Int,
    val ayahNumber: Int,
    val wordIndex: Int,
    val charStart: Int,
    val charEnd: Int,
    val ruleCode: String,
    val sourceName: String,
    val isVerified: Boolean = false,
    val verificationNoteTr: String? = null
)

@Entity(
    tableName = "recitation_references",
    foreignKeys = [
        ForeignKey(
            entity = AyahEntity::class,
            parentColumns = ["surahNumber", "numberInSurah"],
            childColumns = ["surahNumber", "ayahNumber"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["reciterId", "surahNumber", "ayahNumber"], unique = true),
        Index(value = ["surahNumber", "ayahNumber"])
    ]
)
data class RecitationReferenceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val reciterId: String,
    val reciterNameTr: String,
    val surahNumber: Int,
    val ayahNumber: Int,
    val audioUri: String,
    val isLocalFile: Boolean,
    val durationMs: Long? = null,
    val bitrateKbps: Int? = null,
    val sourceLabel: String
)

@Entity(
    tableName = "user_bookmarks",
    primaryKeys = ["surahNumber", "ayahNumber"],
    indices = [Index(value = ["createdAtMillis"])]
)
data class UserBookmarkEntity(
    val surahNumber: Int,
    val ayahNumber: Int,
    val surahNameTurkish: String,
    val previewArabic: String,
    val noteTr: String? = null,
    val createdAtMillis: Long
)

@Entity(tableName = "dataset_metadata")
data class DatasetMetadataEntity(
    @PrimaryKey val id: Int = 1,
    val datasetId: String,
    val datasetLabelTr: String,
    val sourceName: String,
    val isTestDataset: Boolean,
    val lastImportedAtMillis: Long
)

@Entity(tableName = "memorization_entries", primaryKeys = ["surahNumber", "ayahNumber"])
data class MemorizationEntity(
    val surahNumber: Int,
    val ayahNumber: Int,
    val surahNameTurkish: String,
    val statusName: String,
    val reviewCount: Int,
    val successfulReps: Int = 0,
    val failedAttempts: Int = 0,
    val easeFactor: Float = 2.5f,
    val confidence: Float = 0f,
    val intervalDays: Int,
    val isWeak: Boolean = false,
    val lastMistakeTypeName: String = "NONE",
    val lastReviewedAtMillis: Long?,
    val nextReviewAtMillis: Long
)

@Entity(
    tableName = "memorization_plans",
    indices = [Index(value = ["isActive"]), Index(value = ["surahNumber"])]
)
data class MemorizationPlanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val titleTr: String,
    val surahNumber: Int,
    val surahNameTurkish: String,
    val startAyah: Int,
    val endAyah: Int,
    val dailyNewAyahs: Int,
    val dailyRevisionTarget: Int,
    val preferredModeName: String,
    val isActive: Boolean,
    val createdAtMillis: Long,
    val isSampleData: Boolean = false
)

@Entity(
    tableName = "memorization_history",
    indices = [Index(value = ["timestampMillis"]), Index(value = ["surahNumber"])]
)
data class MemorizationHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val surahNumber: Int,
    val surahNameTurkish: String,
    val startAyah: Int,
    val endAyah: Int,
    val sessionTypeLabelTr: String,
    val learningModeName: String,
    val totalItems: Int,
    val correctCount: Int,
    val textualMistakeCount: Int,
    val uncertainPronunciationCount: Int,
    val accuracyPercent: Int,
    val durationSeconds: Int,
    val notesTr: String?,
    val timestampMillis: Long,
    val isSampleData: Boolean = false
)

@Entity(tableName = "practice_sessions")
data class PracticeSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val typeName: String,
    val surahNumber: Int?,
    val surahNameTurkish: String?,
    val ayahRange: String?,
    val durationMinutes: Int,
    val notesTr: String?,
    val timestampMillis: Long
)

@Entity(tableName = "tajweed_progress")
data class TajweedProgressEntity(
    @PrimaryKey val topicId: String,
    val isCompleted: Boolean,
    val lastStudiedAtMillis: Long?,
    val quizBestScore: Int = 0,
    val quizTotalQuestions: Int = 0,
    val repetitionsCompleted: Int = 0
)

@Entity(tableName = "daily_goals")
data class DailyGoalEntity(
    @PrimaryKey val id: Int = 1,
    val dailyReadingMinutesTarget: Int,
    val dailyVersesMemorizeTarget: Int,
    val dailyTajweedLessonsTarget: Int
)

/**
 * Room relation projection combining a Surah with its ordered Ayahs.
 */
data class SurahWithAyahs(
    @Embedded val surah: SurahEntity,
    @Relation(
        parentColumn = "number",
        entityColumn = "surahNumber"
    )
    val ayahs: List<AyahEntity>
)
