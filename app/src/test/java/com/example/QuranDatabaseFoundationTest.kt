package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.importer.JsonQuranDatasetImporter
import com.example.data.importer.QuranTextIndexer
import com.example.data.local.MurshidDatabase
import com.example.data.local.MurshidDatabaseMigrations
import com.example.domain.model.DataResult
import com.example.domain.model.QuranConstants
import com.squareup.moshi.Moshi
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
class QuranDatabaseFoundationTest {

    private lateinit var context: Context
    private lateinit var database: MurshidDatabase
    private lateinit var moshi: Moshi
    private lateinit var importer: JsonQuranDatasetImporter

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        moshi = Moshi.Builder().build()
        database = Room.inMemoryDatabaseBuilder(context, MurshidDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        importer = JsonQuranDatasetImporter(context, database, moshi)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `constants match canonical Quran surah and ayah counts`() {
        assertEquals(114, QuranConstants.TOTAL_SURAHS)
        assertEquals(6236, QuranConstants.TOTAL_AYAHS)
        assertEquals(30, QuranConstants.TOTAL_JUZ)
        assertEquals(60, QuranConstants.TOTAL_HIZB)
    }

    @Test
    fun `import bundled Al-Fatiha test dataset verifies counts and flags incomplete dataset`() = runBlocking {
        val result = importer.importBundledTestDataset()
        assertTrue("Expected import success, got: $result", result is DataResult.Success)
        val summary = (result as DataResult.Success).data

        // Al-Fatiha test dataset must NEVER be presented as a complete Quran database
        assertTrue(summary.isTestDataset)
        assertEquals(1, summary.importedSurahCount)
        assertEquals(7, summary.importedAyahCount)
        assertEquals(29, summary.importedWordCount)

        val dao = database.quranDao()
        assertEquals(1, dao.getSurahCount())
        assertEquals(7, dao.getAyahCount())
        assertEquals(29, dao.getWordCount())

        val meta = dao.observeDatasetMetadata().first()
        assertNotNull(meta)
        assertTrue(meta!!.isTestDataset)
    }

    @Test
    fun `arabic uthmani text diacritics and word character ranges stay intact`() = runBlocking {
        val expectedAyah1 = "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ"
        val expectedAyah7 = "صِرَٰطَ ٱلَّذِينَ أَنْعَمْتَ عَلَيْهِمْ غَيْرِ ٱلْمَغْضُوبِ عَلَيْهِمْ وَلَا ٱلضَّآلِّينَ"

        val result = importer.importBundledTestDataset()
        assertTrue(result is DataResult.Success)

        val ayahs = database.quranDao().getAyahsOnce(1)
        assertEquals(7, ayahs.size)
        assertEquals(expectedAyah1, ayahs[0].textArabicUthmani)
        assertEquals(expectedAyah7, ayahs[6].textArabicUthmani)
        assertTrue(QuranTextIndexer.containsDiacritics(ayahs[0].textArabicUthmani))
        assertTrue(QuranTextIndexer.containsDiacritics(ayahs[6].textArabicUthmani))

        // Verify exact Surah/Ayah indexing & Hizb metadata
        ayahs.forEachIndexed { index, ayah ->
            assertEquals(1, ayah.surahNumber)
            assertEquals(index + 1, ayah.numberInSurah)
            assertEquals(index + 1, ayah.globalNumber)
            assertEquals(1, ayah.juzNumber)
            assertEquals(1, ayah.hizbNumber)
            assertEquals(1, ayah.hizbQuarterNumber)

            val words = database.quranDao().getWordsForAyahOnce(1, ayah.numberInSurah)
            assertTrue("Expected words for ayah ${ayah.numberInSurah}", words.isNotEmpty())
            words.forEachIndexed { wIdx, word ->
                assertEquals(wIdx + 1, word.wordIndex)
                val sliced = ayah.textArabicUthmani.substring(word.charStartInAyah, word.charEndInAyah)
                assertEquals(word.textArabicUthmani, sliced)
            }
        }
    }

    @Test
    fun `rejects corrupted non-arabic ayah text and preserves database consistency`() = runBlocking {
        // First import valid Al-Fatiha
        assertTrue(importer.importBundledTestDataset() is DataResult.Success)

        val invalidJson = """
            {
              "schemaVersion": 1,
              "datasetId": "corrupt_test",
              "datasetLabelTr": "Bozuk Veri",
              "sourceName": "Test",
              "isTestDataset": true,
              "surahs": [
                {
                  "number": 112,
                  "nameArabic": "سُورَةُ ٱلْإِخْلَٰصِ",
                  "nameTurkish": "İhlâs",
                  "nameTransliteration": "Al-Ikhlaas",
                  "meaningTurkish": "Samimiyet",
                  "revelationType": "Meccan",
                  "ayahCount": 1,
                  "startJuz": 30,
                  "ayahs": [
                    {
                      "globalNumber": 6222,
                      "numberInSurah": 1,
                      "textArabicUthmani": "Corrupted Latin Text",
                      "juz": 30,
                      "page": 604
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val result = importer.importQuranDatasetJson(invalidJson)
        assertTrue("Expected validation failure", result is DataResult.Error)

        // Original valid data remains untouched
        assertEquals(1, database.quranDao().getSurahCount())
        assertEquals(7, database.quranDao().getAyahCount())
    }

    @Test
    fun `rejects surah ayah count mismatch and gap in ayah numbering`() = runBlocking {
        val gapJson = """
            {
              "schemaVersion": 1,
              "datasetId": "gap_test",
              "datasetLabelTr": "Eksik Sıra",
              "sourceName": "Test",
              "isTestDataset": true,
              "surahs": [
                {
                  "number": 108,
                  "nameArabic": "سُورَةُ ٱلْكَوْثَرِ",
                  "nameTurkish": "Kevser",
                  "nameTransliteration": "Al-Kawthar",
                  "meaningTurkish": "Bol Hayır",
                  "revelationType": "Meccan",
                  "ayahCount": 2,
                  "startJuz": 30,
                  "ayahs": [
                    {
                      "globalNumber": 6205,
                      "numberInSurah": 1,
                      "textArabicUthmani": "إِنَّآ أَعْطَيْنَٰكَ ٱلْكَوْثَرَ",
                      "juz": 30,
                      "page": 602
                    },
                    {
                      "globalNumber": 6207,
                      "numberInSurah": 3,
                      "textArabicUthmani": "إِنَّ شَانِئَكَ هُوَ ٱلْأَبْتَرُ",
                      "juz": 30,
                      "page": 602
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val result = importer.importQuranDatasetJson(gapJson)
        assertTrue(result is DataResult.Error)
        assertEquals(0, database.quranDao().getSurahCount())
    }

    @Test
    fun `reimport is idempotent and preserves recitation references and unverified tajweed flag`() = runBlocking {
        assertTrue(importer.importBundledTestDataset() is DataResult.Success)
        assertTrue(importer.importBundledTestDataset() is DataResult.Success)

        assertEquals(1, database.quranDao().getSurahCount())
        assertEquals(7, database.quranDao().getAyahCount())
        assertEquals(29, database.quranDao().getWordCount())

        val refs = database.quranDao().getRecitationReferencesForAyah(1, 1)
        assertEquals(1, refs.size)
        assertEquals("ar.alafasy", refs[0].reciterId)
        assertFalse(refs[0].isLocalFile)
        assertTrue(refs[0].audioUri.startsWith("https://"))

        // Import an explicitly unverified Tajweed annotation and ensure flag is preserved
        val unverifiedAnnJson = """
            {
              "schemaVersion": 1,
              "sourceName": "Birim Testi (Doğrulanmamış)",
              "isVerified": false,
              "annotations": [
                {
                  "surahNumber": 1,
                  "ayahNumber": 1,
                  "wordIndex": 1,
                  "charStart": 0,
                  "charEnd": 2,
                  "ruleCode": "makharij"
                }
              ]
            }
        """.trimIndent()

        val annResult = importer.importTajweedAnnotationsJson(unverifiedAnnJson)
        assertTrue("Expected annotation import success: $annResult", annResult is DataResult.Success)

        val annotations = database.quranDao().observeAnnotationsForAyah(1, 1).first()
        assertEquals(1, annotations.size)
        assertFalse(annotations[0].isVerified)
        assertNotNull(annotations[0].verificationNoteTr)
    }

    @Test
    fun `migration 1 to 2 preserves existing surahs ayahs and migrates bookmarks`(): Unit = runBlocking {
        val dbName = "migration_test_v1_v2.db"
        context.deleteDatabase(dbName)

        // Create a version-1 schema database manually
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
            "INSERT INTO `surahs` VALUES (1, 'سُورَةُ ٱلْفَاتِحَةِ', 'Fâtiha', 'Al-Faatiha', 'Açılış', 'Meccan', 7)"
        )
        rawDb.execSQL(
            "INSERT INTO `ayahs` VALUES (1, 1, 1, 'بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ', 'Rahmân ve Rahîm olan Allah''ın adıyla.', NULL, 1, 1)"
        )
        rawDb.execSQL(
            "INSERT INTO `bookmarks` VALUES (1, 1, 'Fâtiha', 'بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ', 1700000000000)"
        )
        rawDb.version = 1
        rawDb.close()

        // Open with Room v4 using MIGRATION_1_2 -> MIGRATION_2_3 -> MIGRATION_3_4
        val migratedDb = Room.databaseBuilder(context, MurshidDatabase::class.java, dbName)
            .addMigrations(
                MurshidDatabaseMigrations.MIGRATION_1_2,
                MurshidDatabaseMigrations.MIGRATION_2_3,
                MurshidDatabaseMigrations.MIGRATION_3_4
            )
            .allowMainThreadQueries()
            .build()

        // Verify bookmark and ayah data survived migration intact
        val bookmarks = migratedDb.quranDao().observeBookmarks().first()
        assertEquals(1, bookmarks.size)
        assertEquals(1, bookmarks[0].surahNumber)
        assertEquals(1, bookmarks[0].ayahNumber)

        val ayah = migratedDb.quranDao().getAyah(1, 1)
        assertNotNull(ayah)
        assertEquals("بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ", ayah!!.textArabicUthmani)

        migratedDb.close()
        context.deleteDatabase(dbName)
    }
}
