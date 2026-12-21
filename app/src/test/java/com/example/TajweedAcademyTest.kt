package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.MurshidDatabase
import com.example.data.local.MurshidDatabaseMigrations
import com.example.data.repository.ArabicLettersCatalog
import com.example.data.repository.TajweedCurriculumDataSource
import com.example.data.repository.TajweedRepositoryImpl
import com.example.domain.model.MakhrajZone
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TajweedAcademyTest {

    private lateinit var context: Context
    private lateinit var database: MurshidDatabase
    private lateinit var repository: TajweedRepositoryImpl

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MurshidDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = TajweedRepositoryImpl(database.progressDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `curriculum includes all 13 canonical modules with traceable sources and valid quizzes`() {
        val requiredIds = setOf(
            "makharij",
            "sifat",
            "noon_sakinah",
            "meem_sakinah",
            "idgham",
            "ikhfa",
            "izhar",
            "iqlab",
            "madd",
            "qalqalah",
            "ghunnah",
            "waqf",
            "tafkheem_tarqeeq"
        )

        val topics = TajweedCurriculumDataSource.allTopics
        assertEquals(13, topics.size)
        assertEquals(requiredIds, topics.map { it.id }.toSet())
        assertEquals(13, topics.map { it.orderIndex }.toSet().size)

        topics.forEach { topic ->
            assertTrue("Missing Turkish title for ${topic.id}", topic.titleTr.isNotBlank())
            assertTrue("Missing explanation for ${topic.id}", topic.detailedExplanationTr.isNotBlank())
            assertTrue("Missing articulation point for ${topic.id}", topic.articulationPointTr.isNotBlank())
            assertTrue("Missing source reference for ${topic.id}", topic.sourceReferenceTr.isNotBlank())
            assertTrue("Missing quiz questions for ${topic.id}", topic.quizQuestions.isNotEmpty())
            assertTrue("Missing rules/examples for ${topic.id}", topic.keyLettersOrRules.isNotEmpty())
            topic.quizQuestions.forEach { q ->
                assertTrue("Quiz ${q.id} must have >= 2 options", q.optionsTr.size >= 2)
                assertTrue(
                    "Quiz ${q.id} correctOptionIndex out of bounds",
                    q.correctOptionIndex in q.optionsTr.indices
                )
                assertTrue("Quiz ${q.id} missing explanation", q.explanationTr.isNotBlank())
            }
        }
    }

    @Test
    fun `curriculum progresses monotonically from beginner to advanced`() {
        val ordered = TajweedCurriculumDataSource.allTopics.sortedBy { it.orderIndex }
        var previousLevelOrder = 0
        ordered.forEach { topic ->
            assertTrue(
                "Level order went backwards at ${topic.id}: ${topic.level.order} < $previousLevelOrder",
                topic.level.order >= previousLevelOrder
            )
            previousLevelOrder = topic.level.order
        }
    }

    @Test
    fun `arabic letters catalog contains 28 letters mapped across all 5 makhraj zones`() {
        val letters = ArabicLettersCatalog.allLetters
        assertEquals(28, letters.size)
        assertEquals(28, letters.map { it.glyph }.toSet().size)

        MakhrajZone.entries.forEach { zone ->
            val zoneLetters = ArabicLettersCatalog.lettersForZone(zone)
            assertTrue("Expected letters for zone $zone", zoneLetters.isNotEmpty())
            when (zone) {
                MakhrajZone.AL_JAWF -> assertEquals(setOf("ي", "و"), zoneLetters.map { it.glyph }.toSet())
                MakhrajZone.AL_KHAYSHUM -> assertEquals(setOf("ن", "م"), zoneLetters.map { it.glyph }.toSet())
                else -> assertTrue(zoneLetters.all { it.makhrajZone == zone })
            }
        }
    }

    @Test
    fun `repository persists repetition counts and keeps best quiz score`() = runBlocking {
        repository.incrementRepetitionCount("makharij")
        repository.incrementRepetitionCount("makharij")

        var makharij = repository.observeTopics().first().first { it.id == "makharij" }
        assertEquals(2, makharij.repetitionsCompleted)
        assertFalse(makharij.isCompleted)

        // First quiz attempt: 2/2 -> marks completed and keeps best score
        repository.recordQuizScore("makharij", score = 2, totalQuestions = 2)
        makharij = repository.observeTopics().first().first { it.id == "makharij" }
        assertEquals(2, makharij.quizBestScore)
        assertEquals(2, makharij.quizTotalQuestions)
        assertEquals(2, makharij.repetitionsCompleted)
        assertTrue(makharij.isCompleted)

        // Lower subsequent attempt must not overwrite best score or completed status
        repository.recordQuizScore("makharij", score = 1, totalQuestions = 2)
        makharij = repository.observeTopics().first().first { it.id == "makharij" }
        assertEquals(2, makharij.quizBestScore)
        assertTrue(makharij.isCompleted)
    }

    @Test
    fun `migration 3 to 4 preserves existing tajweed progress and adds quiz and repetition columns`(): Unit = runBlocking {
        val dbName = "migration_test_v3_v4.db"
        context.deleteDatabase(dbName)

        // Create a real v1 database and apply MIGRATION_1_2 -> MIGRATION_2_3 to build a valid v3 schema
        val rawDb = SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(dbName), null)
        rawDb.execSQL(
            "CREATE TABLE IF NOT EXISTS `surahs` (`number` INTEGER NOT NULL, `nameArabic` TEXT NOT NULL, `nameTurkish` TEXT NOT NULL, `nameTransliteration` TEXT NOT NULL, `meaningTurkish` TEXT NOT NULL, `revelationType` TEXT NOT NULL, `ayahCount` INTEGER NOT NULL, PRIMARY KEY(`number`))"
        )
        rawDb.execSQL(
            "CREATE TABLE IF NOT EXISTS `ayahs` (`globalNumber` INTEGER NOT NULL, `surahNumber` INTEGER NOT NULL, `numberInSurah` INTEGER NOT NULL, `textArabicUthmani` TEXT NOT NULL, `translationTurkish` TEXT NOT NULL, `audioUrl` TEXT, `juzNumber` INTEGER NOT NULL, `pageNumber` INTEGER NOT NULL, PRIMARY KEY(`surahNumber`, `numberInSurah`))"
        )
        rawDb.execSQL(
            "CREATE TABLE IF NOT EXISTS `bookmarks` (`surahNumber` INTEGER NOT NULL, `ayahNumber` INTEGER NOT NULL, `surahNameTurkish` TEXT NOT NULL, `previewArabic` TEXT NOT NULL, `createdAtMillis` INTEGER NOT NULL, PRIMARY KEY(`surahNumber`, `ayahNumber`))"
        )
        rawDb.execSQL(
            "CREATE TABLE IF NOT EXISTS `memorization_entries` (`surahNumber` INTEGER NOT NULL, `ayahNumber` INTEGER NOT NULL, `surahNameTurkish` TEXT NOT NULL, `statusName` TEXT NOT NULL, `reviewCount` INTEGER NOT NULL, `intervalDays` INTEGER NOT NULL, `lastReviewedAtMillis` INTEGER, `nextReviewAtMillis` INTEGER NOT NULL, PRIMARY KEY(`surahNumber`, `ayahNumber`))"
        )
        rawDb.execSQL(
            "CREATE TABLE IF NOT EXISTS `practice_sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `typeName` TEXT NOT NULL, `surahNumber` INTEGER, `surahNameTurkish` TEXT, `ayahRange` TEXT, `durationMinutes` INTEGER NOT NULL, `notesTr` TEXT, `timestampMillis` INTEGER NOT NULL)"
        )
        rawDb.execSQL(
            "CREATE TABLE IF NOT EXISTS `tajweed_progress` (`topicId` TEXT NOT NULL, `isCompleted` INTEGER NOT NULL, `lastStudiedAtMillis` INTEGER, PRIMARY KEY(`topicId`))"
        )
        rawDb.execSQL(
            "CREATE TABLE IF NOT EXISTS `daily_goals` (`id` INTEGER NOT NULL, `dailyReadingMinutesTarget` INTEGER NOT NULL, `dailyVersesMemorizeTarget` INTEGER NOT NULL, `dailyTajweedLessonsTarget` INTEGER NOT NULL, PRIMARY KEY(`id`))"
        )
        rawDb.execSQL(
            "INSERT INTO `tajweed_progress` VALUES ('izhar', 1, 1700000100000)"
        )
        rawDb.version = 1
        rawDb.close()

        val migratedDb = Room.databaseBuilder(context, MurshidDatabase::class.java, dbName)
            .addMigrations(
                MurshidDatabaseMigrations.MIGRATION_1_2,
                MurshidDatabaseMigrations.MIGRATION_2_3,
                MurshidDatabaseMigrations.MIGRATION_3_4
            )
            .allowMainThreadQueries()
            .build()

        val row = migratedDb.progressDao().getTajweedProgressById("izhar")
        assertNotNull(row)
        assertTrue(row!!.isCompleted)
        assertEquals(1700000100000L, row.lastStudiedAtMillis)
        assertEquals(0, row.quizBestScore)
        assertEquals(0, row.quizTotalQuestions)
        assertEquals(0, row.repetitionsCompleted)

        migratedDb.close()
        context.deleteDatabase(dbName)
    }
}
