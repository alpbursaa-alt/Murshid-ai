package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.data.local.entity.AyahEntity
import com.example.data.local.entity.DatasetMetadataEntity
import com.example.data.local.entity.QuranWordEntity
import com.example.data.local.entity.RecitationReferenceEntity
import com.example.data.local.entity.SurahEntity
import com.example.data.local.entity.SurahWithAyahs
import com.example.data.local.entity.TajweedAnnotationEntity
import com.example.data.local.entity.TajweedRuleEntity
import com.example.data.local.entity.UserBookmarkEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface QuranDao {
    @Query("SELECT * FROM surahs ORDER BY number ASC")
    fun observeSurahs(): Flow<List<SurahEntity>>

    @Query("SELECT COUNT(*) FROM surahs")
    suspend fun getSurahCount(): Int

    @Query("SELECT COUNT(*) FROM surahs")
    fun observeSurahCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM ayahs")
    suspend fun getAyahCount(): Int

    @Query("SELECT COUNT(*) FROM ayahs")
    fun observeAyahCount(): Flow<Int>

    @Query("SELECT DISTINCT surahNumber FROM ayahs ORDER BY surahNumber ASC")
    fun observeCachedSurahNumbers(): Flow<List<Int>>

    @Query("SELECT DISTINCT surahNumber FROM ayahs ORDER BY surahNumber ASC")
    suspend fun getCachedSurahNumbersOnce(): List<Int>

    @Query("SELECT COUNT(*) FROM quran_words")
    fun observeWordCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM quran_words")
    suspend fun getWordCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSurahs(surahs: List<SurahEntity>)

    @Transaction
    @Query("SELECT * FROM surahs WHERE number = :surahNumber LIMIT 1")
    suspend fun getSurahWithAyahs(surahNumber: Int): SurahWithAyahs?

    @Query("SELECT * FROM ayahs WHERE surahNumber = :surahNumber ORDER BY numberInSurah ASC")
    fun observeAyahs(surahNumber: Int): Flow<List<AyahEntity>>

    @Query("SELECT * FROM ayahs WHERE surahNumber = :surahNumber ORDER BY numberInSurah ASC")
    suspend fun getAyahsOnce(surahNumber: Int): List<AyahEntity>

    @Query("SELECT * FROM ayahs WHERE surahNumber = :surahNumber AND numberInSurah = :ayahNumber LIMIT 1")
    suspend fun getAyah(surahNumber: Int, ayahNumber: Int): AyahEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAyahs(ayahs: List<AyahEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWords(words: List<QuranWordEntity>)

    @Query("SELECT * FROM quran_words WHERE surahNumber = :surahNumber AND ayahNumber = :ayahNumber ORDER BY wordIndex ASC")
    fun observeWordsForAyah(surahNumber: Int, ayahNumber: Int): Flow<List<QuranWordEntity>>

    @Query("SELECT * FROM quran_words WHERE surahNumber = :surahNumber AND ayahNumber = :ayahNumber ORDER BY wordIndex ASC")
    suspend fun getWordsForAyahOnce(surahNumber: Int, ayahNumber: Int): List<QuranWordEntity>

    @Query("DELETE FROM quran_words WHERE surahNumber = :surahNumber")
    suspend fun deleteWordsForSurah(surahNumber: Int)

    // Tajweed Rules & Flexible Annotations
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTajweedRules(rules: List<TajweedRuleEntity>)

    @Query("SELECT * FROM tajweed_rules ORDER BY ruleCode ASC")
    fun observeTajweedRules(): Flow<List<TajweedRuleEntity>>

    @Query("SELECT COUNT(*) FROM tajweed_rules")
    fun observeTajweedRuleCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTajweedAnnotations(annotations: List<TajweedAnnotationEntity>)

    @Query("SELECT * FROM tajweed_annotations WHERE surahNumber = :surahNumber AND ayahNumber = :ayahNumber ORDER BY wordIndex ASC, charStart ASC")
    fun observeAnnotationsForAyah(surahNumber: Int, ayahNumber: Int): Flow<List<TajweedAnnotationEntity>>

    @Query("SELECT COUNT(*) FROM tajweed_annotations")
    fun observeAnnotationCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM tajweed_annotations WHERE isVerified = 1")
    fun observeVerifiedAnnotationCount(): Flow<Int>

    // Recitation Reference Metadata
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecitationReferences(refs: List<RecitationReferenceEntity>)

    @Query("SELECT * FROM recitation_references WHERE surahNumber = :surahNumber ORDER BY ayahNumber ASC")
    fun observeRecitationReferencesForSurah(surahNumber: Int): Flow<List<RecitationReferenceEntity>>

    @Query("SELECT * FROM recitation_references WHERE surahNumber = :surahNumber AND ayahNumber = :ayahNumber")
    suspend fun getRecitationReferencesForAyah(surahNumber: Int, ayahNumber: Int): List<RecitationReferenceEntity>

    @Query("SELECT COUNT(*) FROM recitation_references")
    fun observeRecitationReferenceCount(): Flow<Int>

    // Dataset Metadata
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDatasetMetadata(metadata: DatasetMetadataEntity)

    @Query("SELECT * FROM dataset_metadata WHERE id = 1 LIMIT 1")
    fun observeDatasetMetadata(): Flow<DatasetMetadataEntity?>

    @Query("SELECT * FROM dataset_metadata WHERE id = 1 LIMIT 1")
    suspend fun getDatasetMetadata(): DatasetMetadataEntity?

    // User Bookmarks
    @Query("SELECT * FROM user_bookmarks ORDER BY createdAtMillis DESC")
    fun observeBookmarks(): Flow<List<UserBookmarkEntity>>

    @Query("SELECT * FROM user_bookmarks WHERE surahNumber = :surahNumber AND ayahNumber = :ayahNumber LIMIT 1")
    suspend fun findBookmark(surahNumber: Int, ayahNumber: Int): UserBookmarkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: UserBookmarkEntity)

    @Query("DELETE FROM user_bookmarks WHERE surahNumber = :surahNumber AND ayahNumber = :ayahNumber")
    suspend fun deleteBookmark(surahNumber: Int, ayahNumber: Int)
}
