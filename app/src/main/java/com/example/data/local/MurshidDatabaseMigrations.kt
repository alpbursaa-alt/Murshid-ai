package com.example.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Migration from schema version 1 to version 2:
 * - Adds startJuz to surahs.
 * - Rebuilds ayahs with hizbQuarterNumber, hizbNumber, foreign key to surahs, and indexes.
 * - Creates quran_words, tajweed_rules, tajweed_annotations, recitation_references, dataset_metadata.
 * - Migrates existing bookmarks into user_bookmarks without losing user data.
 */
object MurshidDatabaseMigrations {
    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // 1. Add startJuz column to surahs
            db.execSQL("ALTER TABLE surahs ADD COLUMN startJuz INTEGER NOT NULL DEFAULT 1")

            // 2. Rebuild ayahs table with hizb columns, FK, and indexes
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ayahs_new` (
                    `globalNumber` INTEGER NOT NULL,
                    `surahNumber` INTEGER NOT NULL,
                    `numberInSurah` INTEGER NOT NULL,
                    `textArabicUthmani` TEXT NOT NULL,
                    `translationTurkish` TEXT NOT NULL,
                    `audioUrl` TEXT,
                    `juzNumber` INTEGER NOT NULL,
                    `hizbQuarterNumber` INTEGER,
                    `hizbNumber` INTEGER,
                    `pageNumber` INTEGER NOT NULL,
                    PRIMARY KEY(`surahNumber`, `numberInSurah`),
                    FOREIGN KEY(`surahNumber`) REFERENCES `surahs`(`number`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO `ayahs_new` (
                    globalNumber, surahNumber, numberInSurah, textArabicUthmani,
                    translationTurkish, audioUrl, juzNumber, hizbQuarterNumber, hizbNumber, pageNumber
                )
                SELECT
                    globalNumber, surahNumber, numberInSurah, textArabicUthmani,
                    translationTurkish, audioUrl, juzNumber, NULL, NULL, pageNumber
                FROM `ayahs`
                """.trimIndent()
            )
            db.execSQL("DROP TABLE `ayahs`")
            db.execSQL("ALTER TABLE `ayahs_new` RENAME TO `ayahs`")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_ayahs_globalNumber` ON `ayahs` (`globalNumber`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ayahs_surahNumber` ON `ayahs` (`surahNumber`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ayahs_juzNumber` ON `ayahs` (`juzNumber`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ayahs_hizbNumber` ON `ayahs` (`hizbNumber`)")

            // 3. Create quran_words table
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `quran_words` (
                    `globalWordIndex` INTEGER NOT NULL,
                    `surahNumber` INTEGER NOT NULL,
                    `ayahNumber` INTEGER NOT NULL,
                    `wordIndex` INTEGER NOT NULL,
                    `textArabicUthmani` TEXT NOT NULL,
                    `charStartInAyah` INTEGER NOT NULL,
                    `charEndInAyah` INTEGER NOT NULL,
                    PRIMARY KEY(`surahNumber`, `ayahNumber`, `wordIndex`),
                    FOREIGN KEY(`surahNumber`, `ayahNumber`) REFERENCES `ayahs`(`surahNumber`, `numberInSurah`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_quran_words_globalWordIndex` ON `quran_words` (`globalWordIndex`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_quran_words_surahNumber_ayahNumber` ON `quran_words` (`surahNumber`, `ayahNumber`)")

            // 4. Create tajweed_rules table
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `tajweed_rules` (
                    `ruleCode` TEXT NOT NULL,
                    `ruleNameTr` TEXT NOT NULL,
                    `ruleNameArabic` TEXT NOT NULL,
                    `categoryName` TEXT NOT NULL,
                    `shortDescriptionTr` TEXT NOT NULL,
                    `verifiedSource` TEXT NOT NULL,
                    `isCanonicalRule` INTEGER NOT NULL,
                    PRIMARY KEY(`ruleCode`)
                )
                """.trimIndent()
            )
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_tajweed_rules_ruleCode` ON `tajweed_rules` (`ruleCode`)")

            // 5. Create tajweed_annotations table
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `tajweed_annotations` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `surahNumber` INTEGER NOT NULL,
                    `ayahNumber` INTEGER NOT NULL,
                    `wordIndex` INTEGER NOT NULL,
                    `charStart` INTEGER NOT NULL,
                    `charEnd` INTEGER NOT NULL,
                    `ruleCode` TEXT NOT NULL,
                    `sourceName` TEXT NOT NULL,
                    `isVerified` INTEGER NOT NULL,
                    `verificationNoteTr` TEXT,
                    FOREIGN KEY(`surahNumber`, `ayahNumber`, `wordIndex`) REFERENCES `quran_words`(`surahNumber`, `ayahNumber`, `wordIndex`) ON UPDATE NO ACTION ON DELETE CASCADE,
                    FOREIGN KEY(`ruleCode`) REFERENCES `tajweed_rules`(`ruleCode`) ON UPDATE NO ACTION ON DELETE RESTRICT
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_tajweed_annotations_surahNumber_ayahNumber_wordIndex` ON `tajweed_annotations` (`surahNumber`, `ayahNumber`, `wordIndex`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_tajweed_annotations_ruleCode` ON `tajweed_annotations` (`ruleCode`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_tajweed_annotations_isVerified` ON `tajweed_annotations` (`isVerified`)")

            // 6. Create recitation_references table
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `recitation_references` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `reciterId` TEXT NOT NULL,
                    `reciterNameTr` TEXT NOT NULL,
                    `surahNumber` INTEGER NOT NULL,
                    `ayahNumber` INTEGER NOT NULL,
                    `audioUri` TEXT NOT NULL,
                    `isLocalFile` INTEGER NOT NULL,
                    `durationMs` INTEGER,
                    `bitrateKbps` INTEGER,
                    `sourceLabel` TEXT NOT NULL,
                    FOREIGN KEY(`surahNumber`, `ayahNumber`) REFERENCES `ayahs`(`surahNumber`, `numberInSurah`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_recitation_references_reciterId_surahNumber_ayahNumber` ON `recitation_references` (`reciterId`, `surahNumber`, `ayahNumber`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_recitation_references_surahNumber_ayahNumber` ON `recitation_references` (`surahNumber`, `ayahNumber`)")

            // 7. Create dataset_metadata table
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `dataset_metadata` (
                    `id` INTEGER NOT NULL,
                    `datasetId` TEXT NOT NULL,
                    `datasetLabelTr` TEXT NOT NULL,
                    `sourceName` TEXT NOT NULL,
                    `isTestDataset` INTEGER NOT NULL,
                    `lastImportedAtMillis` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )

            // 8. Migrate bookmarks -> user_bookmarks preserving all user data
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `user_bookmarks` (
                    `surahNumber` INTEGER NOT NULL,
                    `ayahNumber` INTEGER NOT NULL,
                    `surahNameTurkish` TEXT NOT NULL,
                    `previewArabic` TEXT NOT NULL,
                    `noteTr` TEXT,
                    `createdAtMillis` INTEGER NOT NULL,
                    PRIMARY KEY(`surahNumber`, `ayahNumber`)
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO `user_bookmarks` (
                    surahNumber, ayahNumber, surahNameTurkish, previewArabic, noteTr, createdAtMillis
                )
                SELECT
                    surahNumber, ayahNumber, surahNameTurkish, previewArabic, NULL, createdAtMillis
                FROM `bookmarks`
                """.trimIndent()
            )
            db.execSQL("DROP TABLE `bookmarks`")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_user_bookmarks_createdAtMillis` ON `user_bookmarks` (`createdAtMillis`)")
        }
    }

    val MIGRATION_2_3: Migration = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE memorization_entries ADD COLUMN successfulReps INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE memorization_entries ADD COLUMN failedAttempts INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE memorization_entries ADD COLUMN easeFactor REAL NOT NULL DEFAULT 2.5")
            db.execSQL("ALTER TABLE memorization_entries ADD COLUMN confidence REAL NOT NULL DEFAULT 0.0")
            db.execSQL("ALTER TABLE memorization_entries ADD COLUMN isWeak INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE memorization_entries ADD COLUMN lastMistakeTypeName TEXT NOT NULL DEFAULT 'NONE'")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `memorization_plans` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `titleTr` TEXT NOT NULL,
                    `surahNumber` INTEGER NOT NULL,
                    `surahNameTurkish` TEXT NOT NULL,
                    `startAyah` INTEGER NOT NULL,
                    `endAyah` INTEGER NOT NULL,
                    `dailyNewAyahs` INTEGER NOT NULL,
                    `dailyRevisionTarget` INTEGER NOT NULL,
                    `preferredModeName` TEXT NOT NULL,
                    `isActive` INTEGER NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL,
                    `isSampleData` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_memorization_plans_isActive` ON `memorization_plans` (`isActive`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_memorization_plans_surahNumber` ON `memorization_plans` (`surahNumber`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `memorization_history` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `surahNumber` INTEGER NOT NULL,
                    `surahNameTurkish` TEXT NOT NULL,
                    `startAyah` INTEGER NOT NULL,
                    `endAyah` INTEGER NOT NULL,
                    `sessionTypeLabelTr` TEXT NOT NULL,
                    `learningModeName` TEXT NOT NULL,
                    `totalItems` INTEGER NOT NULL,
                    `correctCount` INTEGER NOT NULL,
                    `textualMistakeCount` INTEGER NOT NULL,
                    `uncertainPronunciationCount` INTEGER NOT NULL,
                    `accuracyPercent` INTEGER NOT NULL,
                    `durationSeconds` INTEGER NOT NULL,
                    `notesTr` TEXT,
                    `timestampMillis` INTEGER NOT NULL,
                    `isSampleData` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_memorization_history_timestampMillis` ON `memorization_history` (`timestampMillis`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_memorization_history_surahNumber` ON `memorization_history` (`surahNumber`)")
        }
    }

    val MIGRATION_3_4: Migration = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE tajweed_progress ADD COLUMN quizBestScore INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE tajweed_progress ADD COLUMN quizTotalQuestions INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE tajweed_progress ADD COLUMN repetitionsCompleted INTEGER NOT NULL DEFAULT 0")
        }
    }
}
