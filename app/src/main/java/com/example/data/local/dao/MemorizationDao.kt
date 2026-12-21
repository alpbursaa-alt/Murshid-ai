package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.MemorizationEntity
import com.example.data.local.entity.MemorizationHistoryEntity
import com.example.data.local.entity.MemorizationPlanEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MemorizationDao {
    @Query("SELECT * FROM memorization_entries ORDER BY surahNumber ASC, ayahNumber ASC")
    fun observeAll(): Flow<List<MemorizationEntity>>

    @Query("SELECT * FROM memorization_entries WHERE statusName != 'NEW' AND nextReviewAtMillis <= :nowMillis ORDER BY isWeak DESC, nextReviewAtMillis ASC")
    fun observeDue(nowMillis: Long): Flow<List<MemorizationEntity>>

    @Query("SELECT * FROM memorization_entries WHERE isWeak = 1 ORDER BY confidence ASC, nextReviewAtMillis ASC")
    fun observeWeakEntries(): Flow<List<MemorizationEntity>>

    @Query("SELECT * FROM memorization_entries WHERE surahNumber = :surahNumber ORDER BY ayahNumber ASC")
    fun observeBySurah(surahNumber: Int): Flow<List<MemorizationEntity>>

    @Query("SELECT * FROM memorization_entries WHERE surahNumber = :surahNumber AND ayahNumber = :ayahNumber LIMIT 1")
    suspend fun getEntry(surahNumber: Int, ayahNumber: Int): MemorizationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: MemorizationEntity)

    @Query("DELETE FROM memorization_entries WHERE surahNumber = :surahNumber AND ayahNumber = :ayahNumber")
    suspend fun delete(surahNumber: Int, ayahNumber: Int)

    // Personalized Memorization Plans
    @Query("SELECT * FROM memorization_plans ORDER BY isActive DESC, createdAtMillis DESC")
    fun observePlans(): Flow<List<MemorizationPlanEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlan(plan: MemorizationPlanEntity): Long

    @Query("UPDATE memorization_plans SET isActive = :isActive WHERE id = :planId")
    suspend fun setPlanActive(planId: Long, isActive: Boolean)

    @Query("DELETE FROM memorization_plans WHERE id = :planId")
    suspend fun deletePlan(planId: Long)

    // Memorization History
    @Query("SELECT * FROM memorization_history ORDER BY timestampMillis DESC LIMIT :limit")
    fun observeHistory(limit: Int = 100): Flow<List<MemorizationHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(record: MemorizationHistoryEntity): Long

    @Query("DELETE FROM memorization_history WHERE id = :recordId")
    suspend fun deleteHistory(recordId: Long)
}
