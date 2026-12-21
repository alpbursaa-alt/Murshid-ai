package com.example.domain.model

enum class FeatureStatus(val labelTr: String) {
    IMPLEMENTED("Etkin"),
    INFRASTRUCTURE_READY("Altyapı Hazır"),
    PLANNED("Planlanan")
}

object QuranConstants {
    const val TOTAL_SURAHS = 114
    const val TOTAL_AYAHS = 6236
    const val TOTAL_JUZ = 30
    const val TOTAL_HIZB = 60
}

data class Surah(
    val number: Int,
    val nameArabic: String,
    val nameTurkish: String,
    val nameTransliteration: String,
    val meaningTurkish: String,
    val revelationType: String, // "Meccan" / "Medinan"
    val ayahCount: Int,
    val startJuz: Int = 1
) {
    val revelationTypeTr: String
        get() = if (revelationType.equals("Meccan", ignoreCase = true)) "Mekkî" else "Medenî"
}

data class Ayah(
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
) {
    val wordsArabic: List<String>
        get() = textArabicUthmani.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
}

data class QuranWord(
    val surahNumber: Int,
    val ayahNumber: Int,
    val wordIndex: Int, // 1-based index within ayah
    val globalWordIndex: Int,
    val textArabicUthmani: String,
    val charStartInAyah: Int,
    val charEndInAyah: Int
)

/**
 * Flexible Tajweed annotation anchored to a specific word and character range.
 * Unverified annotations are explicitly marked with isVerified = false.
 */
data class TajweedAnnotation(
    val id: Long = 0,
    val surahNumber: Int,
    val ayahNumber: Int,
    val wordIndex: Int,
    val charStart: Int,
    val charEnd: Int,
    val ruleCode: String,
    val ruleNameTr: String,
    val sourceName: String,
    val isVerified: Boolean = false,
    val verificationNoteTr: String? = null
)

data class RecitationReference(
    val id: Long = 0,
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

data class ReadingBookmark(
    val surahNumber: Int,
    val ayahNumber: Int,
    val surahNameTurkish: String,
    val previewArabic: String,
    val noteTr: String? = null,
    val createdAtMillis: Long
)

data class QuranDatabaseStatus(
    val loadedSurahCount: Int = 0,
    val loadedAyahCount: Int = 0,
    val loadedWordCount: Int = 0,
    val loadedRecitationRefCount: Int = 0,
    val loadedTajweedRuleCount: Int = 0,
    val loadedAnnotationCount: Int = 0,
    val verifiedAnnotationCount: Int = 0,
    val datasetLabelTr: String = "Veri seti henüz içe aktarılmadı",
    val isTestSubset: Boolean = true,
    val lastImportedAtMillis: Long? = null
) {
    val isCompleteDatabase: Boolean
        get() = loadedSurahCount == QuranConstants.TOTAL_SURAHS &&
            loadedAyahCount == QuranConstants.TOTAL_AYAHS &&
            !isTestSubset

    val completionLabelTr: String
        get() = when {
            loadedAyahCount == 0 -> "Boş — Veri Seti İçe Aktarın"
            isCompleteDatabase -> "Tam Kur'an Veritabanı (114 / 114 Sure • 6236 Ayet)"
            else -> "Kısmi / Test Veritabanı ($loadedSurahCount / 114 Sure • $loadedAyahCount / 6236 Ayet)"
        }
}

data class DatasetImportSummary(
    val datasetLabelTr: String,
    val importedSurahCount: Int,
    val importedAyahCount: Int,
    val importedWordCount: Int,
    val isTestDataset: Boolean,
    val warningsTr: List<String> = emptyList()
)

data class RecitationImportSummary(
    val reciterNameTr: String,
    val importedReferenceCount: Int,
    val skippedCount: Int = 0
)

sealed class DataResult<out T> {
    data class Success<T>(val data: T, val isFromCache: Boolean = false) : DataResult<T>()
    data class Error(val messageTr: String, val cause: Throwable? = null) : DataResult<Nothing>()
}

sealed class BulkDownloadState {
    data object Idle : BulkDownloadState()
    data class Downloading(
        val completedCount: Int,
        val totalCount: Int,
        val currentSurahNumber: Int,
        val currentSurahNameTr: String,
        val skippedCount: Int = 0
    ) : BulkDownloadState() {
        val progressFraction: Float
            get() = if (totalCount <= 0) 0f else (completedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
    }
    data class Completed(
        val downloadedCount: Int,
        val skippedCount: Int,
        val failedSurahs: List<Int> = emptyList()
    ) : BulkDownloadState()
    data class Cancelled(
        val completedCount: Int,
        val totalCount: Int
    ) : BulkDownloadState()
    data class Error(
        val messageTr: String,
        val completedCount: Int,
        val totalCount: Int,
        val failedSurahs: List<Int> = emptyList()
    ) : BulkDownloadState()
}
