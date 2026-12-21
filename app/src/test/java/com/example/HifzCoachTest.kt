package com.example

import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import com.example.data.local.MurshidDatabase
import com.example.data.local.MurshidDatabaseMigrations
import com.example.data.repository.MemorizationRepositoryImpl
import com.example.domain.engine.HifzExerciseGenerator
import com.example.domain.engine.SpacedRepetitionConfig
import com.example.domain.engine.SpacedRepetitionEngine
import com.example.domain.model.Ayah
import com.example.domain.model.HifzLearningMode
import com.example.domain.model.HintStage
import com.example.domain.model.MemorizationEntry
import com.example.domain.model.MemorizationHistoryRecord
import com.example.domain.model.MemorizationPlan
import com.example.domain.model.MemorizationStatus
import com.example.domain.model.MistakeType
import com.example.domain.model.RecallGrade
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HifzCoachTest {

    private val fatihaAyahs = listOf(
        Ayah(1, 1, 1, "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ", "Rahmân ve Rahîm olan Allah'ın adıyla.", null, 1, 1, 1, 1),
        Ayah(2, 1, 2, "ٱلْحَمْدُ لِلَّهِ رَبِّ ٱلْعَٰلَمِينَ", "Hamd âlemlerin Rabbi Allah'a mahsustur.", null, 1, 1, 1, 1),
        Ayah(3, 1, 3, "ٱلرَّحْمَٰنِ ٱلرَّحِيمِ", "O Rahmân ve Rahîm'dir.", null, 1, 1, 1, 1),
        Ayah(4, 1, 4, "مَٰلِكِ يَوْمِ ٱلدِّينِ", "Din gününün sahibidir.", null, 1, 1, 1, 1),
        Ayah(5, 1, 5, "إِيَّاكَ نَعْبُدُ وَإِيَّاكَ نَسْتَعِينُ", "Yalnız sana ibadet eder ve yalnız senden yardım dileriz.", null, 1, 1, 1, 1),
        Ayah(6, 1, 6, "ٱهْدِنَا ٱلصِّرَٰطَ ٱلْمُسْتَقِيمَ", "Bizi dosdoğru yola ilet.", null, 1, 1, 1, 1),
        Ayah(7, 1, 7, "صِرَٰطَ ٱلَّذِينَ أَنْعَمْتَ عَلَيْهِمْ", "Nimet verdiklerinin yoluna.", null, 1, 1, 1, 1)
    )

    @Test
    fun spacedRepetition_progressesIntervalsAndRespectsCustomConfig() {
        val customConfig = SpacedRepetitionConfig(
            firstSuccessIntervalDays = 2,
            secondSuccessIntervalDays = 5,
            thirdSuccessIntervalDays = 10,
            maxIntervalDays = 60
        )
        val engine = SpacedRepetitionEngine(customConfig)
        val t0 = 1_700_000_000_000L

        val step1 = engine.scheduleNext(null, RecallGrade.GOOD, nowMillis = t0)
        assertEquals(2, step1.intervalDays)
        assertEquals(1, step1.successfulReps)
        assertEquals(0, step1.failedAttempts)
        assertEquals(MemorizationStatus.MEMORIZED, step1.updatedStatus)

        val e1 = MemorizationEntry(
            1, 1, "Fâtiha", step1.updatedStatus, step1.reviewCount,
            step1.successfulReps, step1.failedAttempts, step1.easeFactor,
            step1.confidence, step1.intervalDays, step1.isWeak,
            step1.lastMistakeType, step1.lastReviewedAtMillis, step1.nextReviewAtMillis
        )
        val step2 = engine.scheduleNext(e1, RecallGrade.GOOD, nowMillis = t0 + 1000L)
        assertEquals(5, step2.intervalDays)
        assertEquals(2, step2.successfulReps)

        val e2 = e1.copy(
            reviewCount = step2.reviewCount,
            successfulReps = step2.successfulReps,
            intervalDays = step2.intervalDays,
            confidence = step2.confidence
        )
        val step3 = engine.scheduleNext(e2, RecallGrade.EASY, nowMillis = t0 + 2000L)
        assertTrue(step3.intervalDays > 10)
        assertTrue(step3.easeFactor > customConfig.initialEaseFactor)
        assertFalse(step3.isWeak)
    }

    @Test
    fun spacedRepetition_distinguishesTextualFailureFromUncertainPronunciation() {
        val engine = SpacedRepetitionEngine()
        val base = MemorizationEntry(
            surahNumber = 1,
            ayahNumber = 2,
            surahNameTurkish = "Fâtiha",
            status = MemorizationStatus.MEMORIZED,
            reviewCount = 3,
            successfulReps = 3,
            failedAttempts = 0,
            easeFactor = 2.5f,
            confidence = 0.8f,
            intervalDays = 7,
            isWeak = false,
            lastMistakeType = MistakeType.NONE,
            lastReviewedAtMillis = 100L,
            nextReviewAtMillis = 200L
        )

        val uncertain = engine.scheduleNext(base, RecallGrade.GOOD, MistakeType.UNCERTAIN_PRONUNCIATION, nowMillis = 300L)
        assertEquals("Uncertain pronunciation must not increment textual failure count", 0, uncertain.failedAttempts)
        assertEquals(4, uncertain.successfulReps)
        assertEquals(MistakeType.UNCERTAIN_PRONUNCIATION, uncertain.lastMistakeType)

        val textualFail = engine.scheduleNext(base, RecallGrade.FORGOT, MistakeType.TEXTUAL_RECALL_ERROR, nowMillis = 400L)
        assertEquals(1, textualFail.failedAttempts)
        assertEquals(1, textualFail.intervalDays)
        assertEquals(MemorizationStatus.NEEDS_REVIEW, textualFail.updatedStatus)
        assertTrue(textualFail.isWeak)
        assertTrue(textualFail.confidence < base.confidence)
    }

    @Test
    fun exerciseGenerator_filtersRangesAndBuildsProgressiveHints() {
        val range = HifzExerciseGenerator.filterAyahRange(fatihaAyahs, startAyah = 5, endAyah = 2)
        assertEquals(listOf(2, 3, 4, 5), range.map { it.numberInSurah })

        val ayah = fatihaAyahs.first()
        assertNull(HifzExerciseGenerator.buildProgressiveHintText(ayah, HintStage.HIDDEN))
        val firstWordHint = HifzExerciseGenerator.buildProgressiveHintText(ayah, HintStage.FIRST_WORD)
        assertNotNull(firstWordHint)
        assertTrue(firstWordHint!!.startsWith(ayah.wordsArabic.first()))
        val halfHint = HifzExerciseGenerator.buildProgressiveHintText(ayah, HintStage.HALF_VERSE)
        assertNotNull(halfHint)
        val fullHint = HifzExerciseGenerator.buildProgressiveHintText(ayah, HintStage.FULL_TEXT)
        assertEquals(ayah.textArabicUthmani, fullHint)
    }

    @Test
    fun exerciseGenerator_buildsValidWordCompletionAndRandomTransitionTests() {
        val rng = Random(42)
        val wordQ = HifzExerciseGenerator.createWordCompletionQuestion(
            targetAyah = fatihaAyahs[1],
            distractorPoolAyahs = fatihaAyahs,
            optionCount = 4,
            random = rng
        )
        assertNotNull(wordQ)
        assertEquals(4, wordQ!!.options.size)
        assertEquals(4, wordQ.options.distinct().size)
        assertTrue(wordQ.options.contains(wordQ.correctWord))
        assertEquals(wordQ.words[wordQ.blankIndex], wordQ.correctWord)

        val continuationQ = HifzExerciseGenerator.createRandomAyahQuestion(
            rangeAyahs = fatihaAyahs,
            isTransitionMode = false,
            excludeAyahNumber = 3,
            random = rng
        )
        assertNotNull(continuationQ)
        assertNotNull(continuationQ!!.targetNextAyah)
        assertEquals(continuationQ.promptAyah.numberInSurah + 1, continuationQ.targetNextAyah!!.numberInSurah)
        assertEquals(continuationQ.targetNextAyah!!.textArabicUthmani, continuationQ.expectedAnswerArabic)

        val transitionQ = HifzExerciseGenerator.createRandomAyahQuestion(
            rangeAyahs = fatihaAyahs,
            isTransitionMode = true,
            random = rng
        )
        assertNotNull(transitionQ)
        assertTrue(transitionQ!!.promptTextArabic.startsWith("..."))
        assertTrue(transitionQ.isTransitionMode)
    }

    @Test
    fun repository_tracksPlansHistoryAndSrsProgressInRoom() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val db = Room.inMemoryDatabaseBuilder(context, MurshidDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repo = MemorizationRepositoryImpl(db.memorizationDao(), SpacedRepetitionEngine())

        val planId = repo.savePlan(
            MemorizationPlan(
                titleTr = "Fâtiha Günlük Plan",
                surahNumber = 1,
                surahNameTurkish = "Fâtiha",
                startAyah = 1,
                endAyah = 7,
                dailyNewAyahs = 2,
                dailyRevisionTarget = 5,
                preferredMode = HifzLearningMode.RECALL
            )
        )
        assertTrue(planId > 0)
        assertEquals(1, repo.observePlans().first().size)

        repo.recordGradedRecall(1, 1, "Fâtiha", RecallGrade.GOOD, MistakeType.NONE, nowMillis = 1000L)
        repo.recordGradedRecall(1, 2, "Fâtiha", RecallGrade.FORGOT, MistakeType.TEXTUAL_RECALL_ERROR, nowMillis = 2000L)
        assertEquals(2, repo.observeAllEntries().first().size)
        assertEquals(1, repo.observeWeakEntries().first().size)
        assertEquals(2, repo.observeWeakEntries().first().first().ayahNumber)

        repo.recordHistory(
            MemorizationHistoryRecord(
                surahNumber = 1,
                surahNameTurkish = "Fâtiha",
                startAyah = 1,
                endAyah = 4,
                sessionTypeLabelTr = "Gizli Ayet Testi",
                learningMode = HifzLearningMode.RECALL,
                totalItems = 4,
                correctCount = 3,
                textualMistakeCount = 1,
                uncertainPronunciationCount = 0,
                accuracyPercent = 75,
                durationSeconds = 120
            )
        )
        val logs = repo.observeHistory().first()
        assertEquals(1, logs.size)
        assertEquals(75, logs.first().accuracyPercent)
        assertEquals(1, logs.first().textualMistakeCount)
        assertEquals(0, logs.first().uncertainPronunciationCount)

        db.close()
    }

    @Test
    fun migration2To3_preservesExistingEntriesAndCreatesNewTables(): Unit {
        val context = RuntimeEnvironment.getApplication()
        val dbName = "migration_2_3_test.db"
        context.deleteDatabase(dbName)

        val helper: SupportSQLiteOpenHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `memorization_entries` (
                                `surahNumber` INTEGER NOT NULL,
                                `ayahNumber` INTEGER NOT NULL,
                                `surahNameTurkish` TEXT NOT NULL,
                                `statusName` TEXT NOT NULL,
                                `reviewCount` INTEGER NOT NULL,
                                `intervalDays` INTEGER NOT NULL,
                                `lastReviewedAtMillis` INTEGER,
                                `nextReviewAtMillis` INTEGER NOT NULL,
                                PRIMARY KEY(`surahNumber`, `ayahNumber`)
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            "INSERT INTO memorization_entries VALUES (1, 1, 'Fâtiha', 'MEMORIZED', 2, 3, 1000, 2000)"
                        )
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                }).build()
        )

        val writable = helper.writableDatabase
        MurshidDatabaseMigrations.MIGRATION_2_3.migrate(writable)

        writable.query("SELECT surahNumber, ayahNumber, reviewCount, easeFactor, isWeak, lastMistakeTypeName FROM memorization_entries").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
            assertEquals(1, c.getInt(1))
            assertEquals(2, c.getInt(2))
            assertEquals(2.5f, c.getFloat(3), 0.01f)
            assertEquals(0, c.getInt(4))
            assertEquals("NONE", c.getString(5))
        }

        writable.query("SELECT name FROM sqlite_master WHERE type='table' AND name IN ('memorization_plans', 'memorization_history')").use { c ->
            assertEquals(2, c.count)
        }

        helper.close()
        context.deleteDatabase(dbName)
    }
}
