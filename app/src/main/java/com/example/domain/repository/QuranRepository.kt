package com.example.domain.repository

import com.example.domain.model.Ayah
import com.example.domain.model.DataResult
import com.example.domain.model.DatasetImportSummary
import com.example.domain.model.QuranDatabaseStatus
import com.example.domain.model.QuranWord
import com.example.domain.model.ReadingBookmark
import com.example.domain.model.RecitationImportSummary
import com.example.domain.model.RecitationReference
import com.example.domain.model.Surah
import com.example.domain.model.TajweedAnnotation
import kotlinx.coroutines.flow.Flow

interface QuranRepository {
    fun observeSurahs(): Flow<List<Surah>>
    suspend fun refreshSurahs(force: Boolean = false): DataResult<List<Surah>>
    fun observeAyahs(surahNumber: Int): Flow<List<Ayah>>
    suspend fun loadSurahAyahs(surahNumber: Int, forceRefresh: Boolean = false): DataResult<List<Ayah>>
    fun observeWordsForAyah(surahNumber: Int, ayahNumber: Int): Flow<List<QuranWord>>
    fun observeTajweedAnnotationsForAyah(surahNumber: Int, ayahNumber: Int): Flow<List<TajweedAnnotation>>
    fun observeRecitationReferencesForSurah(surahNumber: Int): Flow<List<RecitationReference>>
    fun observeDatabaseStatus(): Flow<QuranDatabaseStatus>
    fun observeCachedSurahNumbers(): Flow<Set<Int>>
    suspend fun downloadAllSurahsForOffline(
        onProgress: (com.example.domain.model.BulkDownloadState) -> Unit
    ): com.example.domain.model.BulkDownloadState
    suspend fun importBundledTestDataset(): DataResult<DatasetImportSummary>
    suspend fun importQuranDatasetJson(rawJson: String): DataResult<DatasetImportSummary>
    suspend fun importRecitationMetadataJson(rawJson: String): DataResult<RecitationImportSummary>
    fun observeBookmarks(): Flow<List<ReadingBookmark>>
    suspend fun toggleBookmark(
        surahNumber: Int,
        ayahNumber: Int,
        surahNameTurkish: String,
        previewArabic: String,
        noteTr: String? = null
    )
}
