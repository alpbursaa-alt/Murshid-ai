package com.example.data.importer

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class QuranDatasetJsonDto(
    val schemaVersion: Int = 1,
    val datasetId: String,
    val datasetLabelTr: String,
    val sourceName: String,
    val isTestDataset: Boolean = true,
    val isVerifiedSource: Boolean = false,
    val notesTr: String? = null,
    val surahs: List<SurahDatasetJsonDto>
)

@JsonClass(generateAdapter = true)
data class SurahDatasetJsonDto(
    val number: Int,
    val nameArabic: String,
    val nameTurkish: String,
    val nameTransliteration: String,
    val meaningTurkish: String,
    val revelationType: String,
    val ayahCount: Int,
    val startJuz: Int = 1,
    val ayahs: List<AyahDatasetJsonDto>
)

@JsonClass(generateAdapter = true)
data class AyahDatasetJsonDto(
    val globalNumber: Int,
    val numberInSurah: Int,
    val textArabicUthmani: String,
    val translationTurkish: String = "",
    val juz: Int,
    val hizbQuarter: Int? = null,
    val hizbNumber: Int? = null,
    val page: Int = 1,
    val words: List<WordDatasetJsonDto>? = null
)

@JsonClass(generateAdapter = true)
data class WordDatasetJsonDto(
    val wordIndex: Int,
    val textArabicUthmani: String,
    val charStartInAyah: Int,
    val charEndInAyah: Int
)

@JsonClass(generateAdapter = true)
data class RecitationDatasetJsonDto(
    val schemaVersion: Int = 1,
    val reciterId: String,
    val reciterNameTr: String,
    val sourceLabel: String,
    val isTestDataset: Boolean = true,
    val items: List<RecitationItemJsonDto>
)

@JsonClass(generateAdapter = true)
data class RecitationItemJsonDto(
    val surahNumber: Int,
    val ayahNumber: Int,
    val audioUri: String,
    val isLocalFile: Boolean = false,
    val durationMs: Long? = null,
    val bitrateKbps: Int? = null
)

@JsonClass(generateAdapter = true)
data class TajweedAnnotationDatasetJsonDto(
    val schemaVersion: Int = 1,
    val sourceName: String,
    val isVerified: Boolean = false,
    val verificationNoteTr: String? = null,
    val annotations: List<TajweedAnnotationItemJsonDto>
)

@JsonClass(generateAdapter = true)
data class TajweedAnnotationItemJsonDto(
    val surahNumber: Int,
    val ayahNumber: Int,
    val wordIndex: Int,
    val charStart: Int,
    val charEnd: Int,
    val ruleCode: String
)
