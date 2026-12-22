package com.example

import com.example.data.engine.AndroidOnDeviceArabicSpeechEngine
import com.example.data.engine.ArabicQuranNormalizer
import com.example.data.engine.LocalQuranWordTracker
import com.example.data.engine.LocalTeacherGuidanceEngine
import com.example.data.engine.PcmToWavConverter
import com.example.data.engine.VadSegmentDecider
import com.example.data.engine.WordAssessmentMerger
import com.example.data.repository.LiveRecitationRepositoryImpl
import com.example.domain.engine.ReferenceRecitationProvider
import com.example.domain.engine.TeacherGuidanceRequest
import com.example.domain.engine.TeacherStreamEvent
import com.example.domain.model.AlignedQuranWord
import com.example.domain.model.AppPreferences
import com.example.domain.model.Ayah
import com.example.domain.model.BulkDownloadState
import com.example.domain.model.DailyGoal
import com.example.domain.model.DataResult
import com.example.domain.model.DatasetImportSummary
import com.example.domain.model.FindingCategory
import com.example.domain.model.LearningSummary
import com.example.domain.model.PracticeSession
import com.example.domain.model.PracticeType
import com.example.domain.model.QuranDatabaseStatus
import com.example.domain.model.QuranReciters
import com.example.domain.model.QuranWord
import com.example.domain.model.ReadingBookmark
import com.example.domain.model.RecitationCaptureMode
import com.example.domain.model.RecitationImportSummary
import com.example.domain.model.RecitationReference
import com.example.domain.model.RecitationSessionState
import com.example.domain.model.Surah
import com.example.domain.model.TajweedAnnotation
import com.example.domain.model.WordAlignmentStatus
import com.example.domain.model.WordAssessment
import com.example.domain.repository.LearningProgressRepository
import com.example.domain.repository.QuranRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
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
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LiveRecitationFoundationTest {

    private val sampleFatihaAyahs = listOf(
        Ayah(1, 1, 1, "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ", "Rahmân ve Rahîm olan Allah'ın adıyla.", "https://everyayah.com/data/Alafasy_128kbps/001001.mp3", 1, 1, 1, 1),
        Ayah(2, 1, 2, "ٱلْحَمْدُ لِلَّهِ رَبِّ ٱلْعَٰلَمِينَ", "Hamd âlemlerin Rabbi Allah'a mahsustur.", "https://everyayah.com/data/Alafasy_128kbps/001002.mp3", 1, 1, 1, 1),
        Ayah(3, 1, 3, "ٱلرَّحْمَٰنِ ٱلرَّحِيمِ", "O Rahmân ve Rahîm'dir.", "https://everyayah.com/data/Alafasy_128kbps/001003.mp3", 1, 1, 1, 1),
        Ayah(4, 1, 4, "مَٰلِكِ يَوْمِ ٱلدِّينِ", "Din gününün sahibidir.", "https://everyayah.com/data/Alafasy_128kbps/001004.mp3", 1, 1, 1, 1),
        Ayah(5, 1, 5, "إِيَّاكَ نَعْبُدُ وَإِيَّاكَ نَسْتَعِينُ", "Yalnız sana ibadet eder ve yalnız senden yardım dileriz.", "https://everyayah.com/data/Alafasy_128kbps/001005.mp3", 1, 1, 1, 1),
        Ayah(6, 1, 6, "ٱهْدِنَا ٱلصِّرَٰطَ ٱلْمُسْتَقِيمَ", "Bizi dosdoğru yola ilet.", "https://everyayah.com/data/Alafasy_128kbps/001006.mp3", 1, 1, 1, 1),
        Ayah(7, 1, 7, "صِرَٰطَ ٱلَّذِينَ أَنْعَمْتَ عَلَيْهِمْ", "Nimet verdiklerinin yoluna.", "https://everyayah.com/data/Alafasy_128kbps/001007.mp3", 1, 1, 1, 1)
    )

    private val sampleIkhlasAyahs = listOf(
        Ayah(6222, 112, 1, "قُلْ هُوَ ٱللَّهُ أَحَدٌ", "De ki: O, Allah'tır, bir tektir.", "https://everyayah.com/data/Alafasy_128kbps/112001.mp3", 30, 240, 60, 604),
        Ayah(6223, 112, 2, "ٱللَّهُ ٱلصَّمَدُ", "Allah Samed'dir.", "https://everyayah.com/data/Alafasy_128kbps/112002.mp3", 30, 240, 60, 604),
        Ayah(6224, 112, 3, "لَمْ يَلِدْ وَلَمْ يُولَدْ", "Doğurmamış ve doğurulmamıştır.", "https://everyayah.com/data/Alafasy_128kbps/112003.mp3", 30, 240, 60, 604),
        Ayah(6225, 112, 4, "وَلَمْ يَكُن لَّهُۥ كُفُوًا أَحَدٌۢ", "Hiçbir şey O'na denk değildir.", "https://everyayah.com/data/Alafasy_128kbps/112004.mp3", 30, 240, 60, 604)
    )

    @Test
    fun quranReciters_hasNineVerifiedRecitersAndZeroPaddedUrls() {
        assertEquals(9, QuranReciters.all.size)
        assertEquals(QuranReciters.DEFAULT_RECITER_ID, QuranReciters.byId(null).id)
        assertEquals(QuranReciters.DEFAULT_RECITER_ID, QuranReciters.byId("unknown.id").id)

        val alafasy = QuranReciters.byId("ar.alafasy")
        assertEquals(
            "https://everyayah.com/data/Alafasy_128kbps/001001.mp3",
            alafasy.buildAyahAudioUrl(surahNumber = 1, ayahNumber = 1)
        )

        val husary = QuranReciters.byId("ar.husary")
        assertEquals(
            "https://everyayah.com/data/Husary_128kbps/112004.mp3",
            husary.buildAyahAudioUrl(surahNumber = 112, ayahNumber = 4)
        )
    }

    @Test
    fun arabicQuranNormalizer_normalizesDiacriticsDaggerAlefAndDetectsTajweedReminders() {
        assertEquals("بسم الله الرحمن الرحيم", ArabicQuranNormalizer.normalize("بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ"))
        assertEquals("الرحمن", ArabicQuranNormalizer.normalize("ٱلرَّحْمَٰنِ"))
        assertTrue(ArabicQuranNormalizer.similarity("ٱلرَّحْمَٰنِ", "الرحمان") >= 0.90f)
        assertTrue(ArabicQuranNormalizer.similarity("مَٰلِكِ", "مالك") >= 0.90f)

        val tokens = ArabicQuranNormalizer.tokenizeSpoken("  بسم   الله  الرحيم ")
        assertEquals(listOf("بسم", "الله", "الرحيم"), tokens)

        // Qalqalah (sakin ق / د)
        val qalqalah = ArabicQuranNormalizer.detectTajweedReminderTr("يَلِدْ")
        assertNotNull(qalqalah)
        assertTrue(qalqalah!!.first.contains("Kalkale"))

        // Ghunnah (shaddah on ن / م)
        val ghunnah = ArabicQuranNormalizer.detectTajweedReminderTr("إِنَّ")
        assertNotNull(ghunnah)
        assertTrue(ghunnah!!.first.contains("Gunne"))

        // Dagger alef (med-i tabii)
        val daggerAlef = ArabicQuranNormalizer.detectTajweedReminderTr("ٱلرَّحْمَٰنِ")
        assertNotNull(daggerAlef)
        assertTrue(daggerAlef!!.first.contains("Med"))
    }

    @Test
    fun localQuranWordTracker_handlesExactPartialSkipWrongWordAndSelfCorrection() {
        val tracker = LocalQuranWordTracker()
        val words = listOf(
            AlignedQuranWord(0, 1, 1, 1, "بِسْمِ", status = WordAlignmentStatus.ACTIVE),
            AlignedQuranWord(1, 1, 1, 2, "ٱللَّهِ", status = WordAlignmentStatus.PENDING),
            AlignedQuranWord(2, 1, 1, 3, "ٱلرَّحْمَٰنِ", status = WordAlignmentStatus.PENDING),
            AlignedQuranWord(3, 1, 1, 4, "ٱلرَّحِيمِ", status = WordAlignmentStatus.PENDING)
        )

        // 1) Incremental partial transcript matches first two words
        val u1 = tracker.processTranscript(
            utteranceId = 1,
            transcriptArabic = "بسم",
            isFinal = false,
            words = words,
            timestampSeconds = 1
        )
        assertEquals(WordAlignmentStatus.RECOGNIZED, u1.updatedWords[0].status)
        assertEquals(WordAlignmentStatus.ACTIVE, u1.updatedWords[1].status)
        assertEquals(1, u1.currentWordGlobalIndex)

        // Feeding expanded partial transcript in the same utterance only consumes newly added token
        val u2 = tracker.processTranscript(
            utteranceId = 1,
            transcriptArabic = "بسم الله",
            isFinal = false,
            words = u1.updatedWords,
            timestampSeconds = 2
        )
        assertEquals(WordAlignmentStatus.RECOGNIZED, u2.updatedWords[0].status)
        assertEquals(WordAlignmentStatus.RECOGNIZED, u2.updatedWords[1].status)
        assertEquals(1, u2.newlyRecognizedCount)
        assertTrue(u2.newFindings.isEmpty())

        // 2) Skipping word 3 ("الرحمن") and saying word 4 ("الرحيم") marks word 3 OMITTED
        val u3 = tracker.processTranscript(
            utteranceId = 1,
            transcriptArabic = "بسم الله الرحيم",
            isFinal = true,
            words = u2.updatedWords,
            timestampSeconds = 3
        )
        assertEquals(WordAlignmentStatus.OMITTED, u3.updatedWords[2].status)
        assertEquals(WordAlignmentStatus.RECOGNIZED, u3.updatedWords[3].status)
        assertEquals(1, u3.newFindings.size)
        assertEquals(FindingCategory.CONFIRMED_TEXTUAL_MISTAKE, u3.newFindings.first().category)
        assertTrue(u3.completedRange)
        assertEquals(75, u3.scorePercent)

        // 3) Self-correction: learner re-reads skipped word 3 cleanly => flips back to RECOGNIZED
        val u4 = tracker.processTranscript(
            utteranceId = 2,
            transcriptArabic = "الرحمن",
            isFinal = true,
            words = u3.updatedWords,
            timestampSeconds = 5
        )
        assertEquals(WordAlignmentStatus.RECOGNIZED, u4.updatedWords[2].status)
        assertEquals(100, u4.scorePercent)

        // 4) Wrong word mismatch captures heard Arabic word
        tracker.reset(0)
        val wrong = tracker.processTranscript(
            utteranceId = 3,
            transcriptArabic = "سلام",
            isFinal = true,
            words = words,
            timestampSeconds = 6
        )
        assertEquals(WordAlignmentStatus.WRONG_WORD, wrong.updatedWords[0].status)
        assertEquals("سلام", wrong.updatedWords[0].heardWordArabic)
        assertEquals(1, wrong.newFindings.size)
        assertFalse(wrong.newFindings.first().isMockData)
    }

    @Test
    fun localTeacherGuidanceEngine_generatesHonestOfflineTurkishGuidance() = runTest {
        val engine = LocalTeacherGuidanceEngine()
        assertFalse(engine.isMockEngine)
        assertTrue(engine.engineNameTr.contains("Çevrimdışı"))

        val events = engine.generateGuidance(
            TeacherGuidanceRequest(
                surahNameTr = "Fâtiha",
                activeAyah = sampleFatihaAyahs.first(),
                learnerQuestionTr = "tecvid hatırlatması",
                focusedFinding = null,
                conversationHistory = emptyList()
            )
        ).toList()

        val completed = events.filterIsInstance<TeacherStreamEvent.Completed>().single()
        assertTrue(completed.fullTextTr.contains("Fâtiha 1. ayet"))
        assertTrue(completed.fullTextTr.contains("Med-i Tabîî"))
    }

    @Test
    fun pcmToWav_producesValidRiffWaveHeader() {
        val pcm = ByteArray(320) { (it % 127).toByte() }
        val wav = PcmToWavConverter.pcmToWav(pcm, sampleRateHz = 16_000, channels = 1, bitsPerSample = 16)

        assertEquals(44 + pcm.size, wav.size)
        assertEquals("RIFF", String(wav, 0, 4))
        assertEquals("WAVE", String(wav, 8, 4))
        assertEquals("fmt ", String(wav, 12, 4))
        assertEquals("data", String(wav, 36, 4))

        val bb = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(36 + pcm.size, bb.getInt(4))
        assertEquals(1.toShort(), bb.getShort(20))
        assertEquals(1.toShort(), bb.getShort(22))
        assertEquals(16_000, bb.getInt(24))
        assertEquals(pcm.size, bb.getInt(40))
    }

    @Test
    fun findingCategoryTaxonomy_includesCorrectRecitationAndOnlyTextualIsConfirmed() {
        assertEquals(7, FindingCategory.entries.size)
        assertTrue(FindingCategory.CORRECT_RECITATION in FindingCategory.entries)
        val confirmed = FindingCategory.entries.filter { it.isConfirmedMistake }
        assertEquals(listOf(FindingCategory.CONFIRMED_TEXTUAL_MISTAKE), confirmed)
    }

    @Test
    fun vadSegmentDecider_cutsAtPauseAfterMinSpeechOrAtMaxLength() {
        val vad = VadSegmentDecider(
            speechThresholdDb = 38.0,
            minSpeechDurationMs = 1_400L,
            trailingSilenceToCutMs = 900L,
            maxSegmentDurationMs = 12_000L
        )

        assertFalse(vad.onFrame(db = 22.0, frameDurationMs = 500L))
        assertFalse(vad.hasMeaningfulSpeech())

        assertFalse(vad.onFrame(db = 50.0, frameDurationMs = 800L))
        assertTrue(vad.hasMeaningfulSpeech())
        assertFalse(vad.onFrame(db = 25.0, frameDurationMs = 900L))

        vad.reset()
        assertFalse(vad.onFrame(db = 52.0, frameDurationMs = 1_500L))
        assertFalse(vad.onFrame(db = 20.0, frameDurationMs = 500L))
        assertTrue(vad.onFrame(db = 20.0, frameDurationMs = 400L))

        vad.reset()
        assertFalse(vad.onFrame(db = 55.0, frameDurationMs = 11_000L))
        assertTrue(vad.onFrame(db = 55.0, frameDurationMs = 1_000L))
    }

    @Test
    fun wordAssessmentMerger_appliesStatusesToTargetAyahAndResetsCleanly() {
        val words = listOf(
            AlignedQuranWord(0, 1, 1, 1, "بِسْمِ", status = WordAlignmentStatus.ACTIVE),
            AlignedQuranWord(1, 1, 1, 2, "ٱللَّهِ", status = WordAlignmentStatus.PENDING),
            AlignedQuranWord(2, 1, 1, 3, "ٱلرَّحْمَٰنِ", status = WordAlignmentStatus.PENDING),
            AlignedQuranWord(3, 1, 1, 4, "ٱلرَّحِيمِ", status = WordAlignmentStatus.PENDING),
            AlignedQuranWord(4, 1, 2, 1, "ٱلْحَمْدُ", status = WordAlignmentStatus.PENDING)
        )

        val assessments = listOf(
            WordAssessment(1, "بِسْمِ", "بِسْمِ", WordAlignmentStatus.RECOGNIZED),
            WordAssessment(2, "ٱللَّهِ", null, WordAlignmentStatus.OMITTED),
            WordAssessment(3, "ٱلرَّحْمَٰنِ", "ٱلرَّحِيمِ", WordAlignmentStatus.WRONG_WORD),
            WordAssessment(4, "ٱلرَّحِيمِ", "ٱلرَّحِيمِ", WordAlignmentStatus.NEEDS_ATTENTION)
        )

        val applied = WordAssessmentMerger.applyToAyah(words, targetAyahNumber = 1, assessments = assessments)
        assertEquals(WordAlignmentStatus.RECOGNIZED, applied[0].status)
        assertEquals(WordAlignmentStatus.OMITTED, applied[1].status)
        assertEquals(WordAlignmentStatus.WRONG_WORD, applied[2].status)
        assertEquals("ٱلرَّحِيمِ", applied[2].heardWordArabic)
        assertEquals(WordAlignmentStatus.NEEDS_ATTENTION, applied[3].status)
        assertEquals(WordAlignmentStatus.PENDING, applied[4].status)

        val reset = WordAssessmentMerger.resetAyahWords(applied, targetAyahNumber = 1)
        assertEquals(WordAlignmentStatus.ACTIVE, reset[0].status)
        assertEquals(WordAlignmentStatus.PENDING, reset[1].status)
        assertNull(reset[2].heardWordArabic)
    }

    @Test
    fun repository_supportsMultiSurahLoadingCaptureModeAndLocalEngine() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val repo = LiveRecitationRepositoryImpl(
            quranRepository = FakeQuranRepo(mapOf(1 to sampleFatihaAyahs, 112 to sampleIkhlasAyahs)),
            learningProgressRepository = FakeProgressRepo(),
            localSpeechEngine = AndroidOnDeviceArabicSpeechEngine(context),
            referenceRecitationProvider = FakeRefProvider(),
            guidanceEngine = LocalTeacherGuidanceEngine(),
            wordTracker = LocalQuranWordTracker()
        )

        assertTrue(repo.session.value.connectionStatusTr.contains("Çevrimdışı"))
        assertEquals(RecitationCaptureMode.CONTINUOUS_VAD, repo.session.value.captureMode)

        repo.loadSurahRange(surahNumber = 1, startAyah = 1, endAyah = 4)
        assertEquals(1, repo.session.value.surahNumber)
        assertEquals(4, repo.session.value.selectedAyahs.size)
        assertTrue(repo.session.value.alignedWords.isNotEmpty())

        repo.loadSurahRange(surahNumber = 112, startAyah = 1, endAyah = null)
        assertEquals(112, repo.session.value.surahNumber)
        assertEquals(4, repo.session.value.selectedAyahs.size)

        repo.setCaptureMode(RecitationCaptureMode.AYAH_BY_AYAH)
        assertEquals(RecitationCaptureMode.AYAH_BY_AYAH, repo.session.value.captureMode)
        repo.setCaptureMode(RecitationCaptureMode.CONTINUOUS_VAD)
        assertEquals(RecitationCaptureMode.CONTINUOUS_VAD, repo.session.value.captureMode)

        repo.startRepeatAyah(2)
        assertTrue(repo.session.value.isRepeatingPassage)
        assertEquals(2, repo.session.value.repeatingAyahNumber)

        repo.stopSession(logPracticeIfEligible = false)
        assertEquals(RecitationSessionState.Idle, repo.session.value.sessionState)
        repo.release()
    }

    @Test
    fun bulkDownloadStateAndAppPreferencesDefaults_areConsistent() {
        val progress = BulkDownloadState.Downloading(
            completedCount = 57,
            totalCount = 114,
            currentSurahNumber = 58,
            currentSurahNameTr = "Mücâdele",
            skippedCount = 10
        )
        assertEquals(0.5f, progress.progressFraction, 0.001f)

        val zeroProgress = BulkDownloadState.Downloading(0, 0, 1, "Fâtiha")
        assertEquals(0f, zeroProgress.progressFraction, 0.001f)

        val defaults = AppPreferences()
        assertEquals("", defaults.userName)
        assertFalse(defaults.hasCompletedOnboarding)
        assertEquals(QuranReciters.DEFAULT_RECITER_ID, defaults.selectedReciterId)
    }

    private class FakeRefProvider : ReferenceRecitationProvider {
        override suspend fun getReferenceForAyah(surahNumber: Int, ayahNumber: Int): RecitationReference? = null
        override suspend fun getReferencesForSurah(surahNumber: Int): List<RecitationReference> = emptyList()
    }

    private class FakeQuranRepo(
        private val ayahsBySurah: Map<Int, List<Ayah>>
    ) : QuranRepository {
        override fun observeSurahs(): Flow<List<Surah>> = flowOf(emptyList())
        override suspend fun refreshSurahs(force: Boolean): DataResult<List<Surah>> = DataResult.Success(emptyList())
        override fun observeAyahs(surahNumber: Int): Flow<List<Ayah>> =
            flowOf(ayahsBySurah[surahNumber].orEmpty())
        override suspend fun loadSurahAyahs(surahNumber: Int, forceRefresh: Boolean): DataResult<List<Ayah>> {
            val data = ayahsBySurah[surahNumber].orEmpty()
            return if (data.isNotEmpty()) DataResult.Success(data) else DataResult.Error("Bulunamadı")
        }
        override fun observeWordsForAyah(surahNumber: Int, ayahNumber: Int): Flow<List<QuranWord>> = flowOf(emptyList())
        override fun observeTajweedAnnotationsForAyah(surahNumber: Int, ayahNumber: Int): Flow<List<TajweedAnnotation>> = flowOf(emptyList())
        override fun observeRecitationReferencesForSurah(surahNumber: Int): Flow<List<RecitationReference>> = flowOf(emptyList())
        override fun observeDatabaseStatus(): Flow<QuranDatabaseStatus> = flowOf(QuranDatabaseStatus())
        override fun observeCachedSurahNumbers(): Flow<Set<Int>> = flowOf(ayahsBySurah.keys)
        override suspend fun downloadAllSurahsForOffline(
            onProgress: (BulkDownloadState) -> Unit
        ): BulkDownloadState = BulkDownloadState.Completed(downloadedCount = 0, skippedCount = ayahsBySurah.size)
        override suspend fun importBundledTestDataset(): DataResult<DatasetImportSummary> =
            DataResult.Success(DatasetImportSummary("Test", 1, 7, 0, true))
        override suspend fun importQuranDatasetJson(rawJson: String): DataResult<DatasetImportSummary> =
            DataResult.Error("Not used")
        override suspend fun importRecitationMetadataJson(rawJson: String): DataResult<RecitationImportSummary> =
            DataResult.Error("Not used")
        override fun observeBookmarks(): Flow<List<ReadingBookmark>> = flowOf(emptyList())
        override suspend fun toggleBookmark(surahNumber: Int, ayahNumber: Int, surahNameTurkish: String, previewArabic: String, noteTr: String?) = Unit
    }

    private class FakeProgressRepo : LearningProgressRepository {
        override fun observeRecentSessions(limit: Int): Flow<List<PracticeSession>> = flowOf(emptyList())
        override fun observeDailyGoal(): Flow<DailyGoal> = MutableStateFlow(DailyGoal())
        override fun observeLearningSummary(): Flow<LearningSummary> = flowOf(
            LearningSummary(
                todayReadingMinutes = 0,
                totalReadingMinutes = 0,
                memorizedAyahCount = 0,
                dueReviewCount = 0,
                completedTajweedCount = 0,
                totalTajweedCount = 10,
                streakDays = 0,
                weeklyPoints = emptyList(),
                recentSessions = emptyList(),
                recommendations = emptyList()
            )
        )
        override suspend fun logPracticeSession(
            type: PracticeType,
            surahNumber: Int?,
            surahNameTurkish: String?,
            ayahRange: String?,
            durationMinutes: Int,
            notesTr: String?
        ) = Unit
        override suspend fun updateDailyGoal(goal: DailyGoal) = Unit
    }
}
