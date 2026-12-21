package com.example.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.example.data.local.dao.MemorizationDao
import com.example.data.local.dao.ProgressDao
import com.example.data.local.dao.QuranDao
import com.example.data.local.entity.AyahEntity
import com.example.data.local.entity.DailyGoalEntity
import com.example.data.local.entity.DatasetMetadataEntity
import com.example.data.local.entity.MemorizationEntity
import com.example.data.local.entity.MemorizationHistoryEntity
import com.example.data.local.entity.MemorizationPlanEntity
import com.example.data.local.entity.PracticeSessionEntity
import com.example.data.local.entity.QuranWordEntity
import com.example.data.local.entity.RecitationReferenceEntity
import com.example.data.local.entity.SurahEntity
import com.example.data.local.entity.TajweedAnnotationEntity
import com.example.data.local.entity.TajweedProgressEntity
import com.example.data.local.entity.TajweedRuleEntity
import com.example.data.local.entity.UserBookmarkEntity

@Database(
    entities = [
        SurahEntity::class,
        AyahEntity::class,
        QuranWordEntity::class,
        TajweedRuleEntity::class,
        TajweedAnnotationEntity::class,
        RecitationReferenceEntity::class,
        UserBookmarkEntity::class,
        DatasetMetadataEntity::class,
        MemorizationEntity::class,
        MemorizationPlanEntity::class,
        MemorizationHistoryEntity::class,
        PracticeSessionEntity::class,
        TajweedProgressEntity::class,
        DailyGoalEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class MurshidDatabase : RoomDatabase() {
    abstract fun quranDao(): QuranDao
    abstract fun memorizationDao(): MemorizationDao
    abstract fun progressDao(): ProgressDao
}
