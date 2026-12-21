package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.DailyGoalEntity
import com.example.data.local.entity.PracticeSessionEntity
import com.example.data.local.entity.TajweedProgressEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ProgressDao {
    @Query("SELECT * FROM daily_goals WHERE id = 1 LIMIT 1")
    fun observeDailyGoal(): Flow<DailyGoalEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailyGoal(goal: DailyGoalEntity)

    @Query("SELECT * FROM practice_sessions ORDER BY timestampMillis DESC LIMIT :limit")
    fun observeRecentSessions(limit: Int): Flow<List<PracticeSessionEntity>>

    @Query("SELECT * FROM practice_sessions ORDER BY timestampMillis DESC")
    fun observeAllSessions(): Flow<List<PracticeSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: PracticeSessionEntity)

    @Query("SELECT * FROM tajweed_progress")
    fun observeTajweedProgress(): Flow<List<TajweedProgressEntity>>

    @Query("SELECT * FROM tajweed_progress WHERE topicId = :topicId LIMIT 1")
    suspend fun getTajweedProgressById(topicId: String): TajweedProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTajweedProgress(progress: TajweedProgressEntity)
}
