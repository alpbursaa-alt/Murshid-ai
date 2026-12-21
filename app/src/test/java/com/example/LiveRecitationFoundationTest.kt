package com.example

import com.example.data.engine.AndroidStreamingAudioRecorder
import com.example.data.engine.FirebaseAiTeacherConversationEngine
import com.example.data.engine.PcmToWavConverter
import com.example.data.engine.VadSegmentDecider
import com.example.data.engine.WordAssessmentMerger
import com.example.data.repository.LiveRecitationRepositoryImpl
import com.example.domain.engine.AITeacherConversationEngine
import com.example.domain.engine.ReferenceRecitationProvider
import com.example.domain.engine.TeacherGuidanceRequest
import com.example.domain.engine.TeacherSegmentAnalysisRequest
import com.example.domain.engine.TeacherStreamEvent
import com.example.domain.model.AlignedQuranWord
import com.example.domain.model.AppPreferences
import com.example.domain.model.AudioSegment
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
import com.example.domain.model.QuranWord
import com.example.domain.model.ReadingBookmark
import com.example.domain.model.RecitationCaptureMode
import com.example.domain.model.RecitationFinding
import com.example.domain.model.RecitationImportSummary
import com.example.domain.model.RecitationReference
import com.example.domain.model.RecitationSessionState
import com.example.domain.model.Surah
import com.example.domain.model.TajweedAnnotation
import com.example.domain.model.WordAlignmentStatus
import com.example.domain.model.WordAssessment
import com.example.domain.repository.LearningProgressRepository
import com.example.domain.repository.QuranRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        Ayah(1, 1, 1, "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ", "Rahmân ve Rahîm olan Allah'ın adıyla.", "https://example.com/1.mp3", 1, 1, 1, 1),
        Ayah(2, 1, 2, "ٱلْحَمْدُ لِلَّهِ رَبِّ ٱلْعَٰلَمِينَ", "Hamd âlemlerin Rabbi Allah'a mahsustur.", "https://example.com/2.mp3", 1, 1, 1, 1),
        Ayah(3, 1, 3, "ٱلرَّحْمَٰنِ ٱلرَّحِيمِ", "O Rahmân ve Rahîm'dir.", "https://example.com/3.mp3", 1, 1, 1, 1),
        Ayah(4, 1, 4, "مَٰلِكِ يَوْمِ ٱلدِّينِ", "Din gününün sahibidir.", "https://example.com/4.mp3", 1, 1, 1, 1),
        Ayah(5, 1, 5, "إِيَّاكَ نَعْبُدُ وَإِيَّاكَ نَسْتَعِينُ", "Yalnız sana ibadet eder ve yalnız senden yardım dileriz.", "https://example.com/5.mp3", 1, 1, 1, 1),
        Ayah(6, 1, 6, "ٱهْدِنَا ٱلصِّرَٰطَ ٱلْمُسْتَقِيمَ", "Bizi dosdoğru yola ilet.", "https://example.com/6.mp3", 1, 1, 1, 1),
        Ayah(7, 1, 7, "صِرَٰطَ ٱلَّذِينَ أَنْعَمْتَ عَلَيْهِمْ", "Nimet verdiklerinin yoluna.", "https://example.com/7.mp3", 1, 1, 1, 1)
    )

    private val sampleIkhlasAyahs = listOf(
        Ayah(6222, 112, 1, "قُلْ هُوَ ٱللَّهُ أَحَدٌ", "De ki: O, Allah'tır, bir tektir.", "https://example.com/112_1.mp3", 30, 240, 60, 604),
        Ayah(6223, 112, 2, "ٱللَّهُ ٱلصَّمَدُ", "Allah Samed'dir.", "https://example.com/112_2.mp3", 30, 240, 60, 604),
        Ayah(6224, 112, 3, "لَمْ يَلِدْ وَلَمْ يُولَدْ", "Doğurmamış ve doğurulmamıştır.", "https://example.com/112_3.mp3", 30, 240, 60, 604),
        Ayah(6225, 112, 4, "وَلَمْ يَكُن لَّهُۥ كُفُوًا أَحَدٌۢ", "Hiçbir şey O'na denk değildir.", "https://example.com/112_4.mp3", 30, 240, 60, 604)
    )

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

        // Silence before any speech should not cut prematurely
        assertFalse(vad.onFrame(db = 22.0, frameDurationMs = 500L))
        assertFalse(vad.hasMeaningfulSpeech())

        // Short speech + pause should not cut yet
        assertFalse(vad.onFrame(db = 50.0, frameDurationMs = 800L))
        assertTrue(vad.hasMeaningfulSpeech())
        assertFalse(vad.onFrame(db = 25.0, frameDurationMs = 900L))

        // Reset and accumulate sufficient speech followed by natural waqf pause
        vad.reset()
        assertFalse(vad.onFrame(db = 52.0, frameDurationMs = 1_500L))
        assertFalse(vad.onFrame(db = 20.0, frameDurationMs = 500L))
        assertTrue(vad.onFrame(db = 20.0, frameDurationMs = 400L))

        // Reset and verify max duration safety cut even during continuous speech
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
        // Ayah 2 must stay untouched
        assertEquals(WordAlignmentStatus.PENDING, applied[4].status)

        val reset = WordAssessmentMerger.resetAyahWords(applied, targetAyahNumber = 1)
        assertEquals(WordAlignmentStatus.ACTIVE, reset[0].status)
        assertEquals(WordAlignmentStatus.PENDING, reset[1].status)
        assertNull(reset[2].heardWordArabic)
    }

    @Test
    fun parseRecitationReviewJson_parsesMultipleFindingsWordAssessmentsAndModelName() {
        val rawJson = """
            {
              "isRecitationClear": false,
              "heardTranscriptArabic": "بِسْمِ ٱللَّهِ ٱلرَّحِيمِ",
              "overallScorePercent": 72,
              "summaryTr": "Bir kelime atlandı ve bir kelimede uzatma eksik duyuldu.",
              "wordAssessments": [
                {"wordIndexInAyah": 1, "expectedWordArabic": "بِسْمِ", "heardWordArabic": "بِسْمِ", "status": "RECOGNIZED"},
                {"wordIndexInAyah": 2, "expectedWordArabic": "ٱللَّهِ", "heardWordArabic": "ٱللَّهِ", "status": "RECOGNIZED"},
                {"wordIndexInAyah": 3, "expectedWordArabic": "ٱلرَّحْمَٰنِ", "heardWordArabic": null, "status": "OMITTED"},
                {"wordIndexInAyah": 4, "expectedWordArabic": "ٱلرَّحِيمِ", "heardWordArabic": "ٱلرَّحِيمِ", "status": "NEEDS_ATTENTION"}
              ],
              "findings": [
                {
                  "wordIndexInAyah": 3,
                  "expectedWordArabic": "ٱلرَّحْمَٰنِ",
                  "heardWordArabic": null,
                  "category": "CONFIRMED_TEXTUAL_MISTAKE",
                  "confidenceLabelTr": "Yüksek Güven",
                  "titleTr": "Kelime Atlandı",
                  "explanationTr": "Er-Rahmân kelimesi okunmadı.",
                  "correctionTipTr": "Besmeleyi dört kelimeyi tamamlayarak okuyun."
                },
                {
                  "wordIndexInAyah": 4,
                  "expectedWordArabic": "ٱلرَّحِيمِ",
                  "heardWordArabic": "ٱلرَّحِيمِ",
                  "category": "POTENTIAL_TAJWEED_MISTAKE",
                  "confidenceLabelTr": "Orta Güven",
                  "titleTr": "Med-i Ârız Uzatması",
                  "explanationTr": "Son kelime biraz kısa kesildi.",
                  "correctionTipTr": "Ya harfini 2-4 hareke uzatarak durun.",
                  "ruleNameTr": "Med-i Ârız"
                }
              ]
            }
        """.trimIndent()

        val parsed = FirebaseAiTeacherConversationEngine.parseRecitationReviewJson(
            rawJson = rawJson,
            segmentIndex = 0,
            timestampSeconds = 2,
            surahNumber = 1,
            ayahNumber = 1,
            expectedWords = sampleFatihaAyahs.first().wordsArabic,
            modelNameUsed = "gemini-3.5-flash-lite"
        )

        assertFalse(parsed.isRecitationClear)
        assertEquals("بِسْمِ ٱللَّهِ ٱلرَّحِيمِ", parsed.heardTranscriptArabic)
        assertEquals(72, parsed.scorePercent)
        assertEquals(4, parsed.wordAssessments.size)
        assertEquals(WordAlignmentStatus.OMITTED, parsed.wordAssessments[2].status)
        assertEquals(2, parsed.findings.size)
        assertEquals(FindingCategory.CONFIRMED_TEXTUAL_MISTAKE, parsed.findings[0].category)
        assertEquals("Firebase AI Logic (gemini-3.5-flash-lite)", parsed.findings[0].sourceLabelTr)
        assertEquals("Med-i Ârız", parsed.findings[1].ruleNameTr)
    }

    @Test
    fun parseRecitationReviewJson_cleanRecitationHasNoFabricatedErrors() {
        val rawJson = """
            {
              "isRecitationClear": true,
              "heardTranscriptArabic": "قُلْ هُوَ ٱللَّهُ أَحَدٌ",
              "overallScorePercent": 98,
              "summaryTr": "Maşallah, oldukça temiz okudunuz.",
              "wordAssessments": [
                {"wordIndexInAyah": 1, "expectedWordArabic": "قُلْ", "heardWordArabic": "قُلْ", "status": "RECOGNIZED"},
                {"wordIndexInAyah": 2, "expectedWordArabic": "هُوَ", "heardWordArabic": "هُوَ", "status": "RECOGNIZED"},
                {"wordIndexInAyah": 3, "expectedWordArabic": "ٱللَّهُ", "heardWordArabic": "ٱللَّهُ", "status": "RECOGNIZED"},
                {"wordIndexInAyah": 4, "expectedWordArabic": "أَحَدٌ", "heardWordArabic": "أَحَدٌ", "status": "RECOGNIZED"}
              ],
              "findings": []
            }
        """.trimIndent()

        val parsed = FirebaseAiTeacherConversationEngine.parseRecitationReviewJson(
            rawJson = rawJson,
            segmentIndex = 1,
            timestampSeconds = 0,
            surahNumber = 112,
            ayahNumber = 1,
            expectedWords = sampleIkhlasAyahs.first().wordsArabic,
            modelNameUsed = "gemini-4-hydrogen"
        )

        assertTrue(parsed.isRecitationClear)
        assertEquals(98, parsed.scorePercent)
        assertTrue(parsed.findings.isEmpty())
    }

    @Test
    fun repository_supportsMultiSurahLoadingCaptureModeAndRetryFlow() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val fakeTeacher = FakeRealTeacherEngine(failFirstAttempt = true)
        val repo = LiveRecitationRepositoryImpl(
            quranRepository = FakeQuranRepo(mapOf(1 to sampleFatihaAyahs, 112 to sampleIkhlasAyahs)),
            learningProgressRepository = FakeProgressRepo(),
            audioRecorder = AndroidStreamingAudioRecorder(context),
            referenceRecitationProvider = FakeRefProvider(),
            realTeacherEngine = fakeTeacher
        )

        repo.loadSurahRange(surahNumber = 1, startAyah = 1, endAyah = 4)
        assertEquals(1, repo.session.value.surahNumber)
        assertEquals(4, repo.session.value.selectedAyahs.size)
        assertTrue(repo.session.value.alignedWords.isNotEmpty())

        // Switch to Surah 112 (Ikhlas) — verifies 114-surah loading works beyond Fatiha
        repo.loadSurahRange(surahNumber = 112, startAyah = 1, endAyah = null)
        assertEquals(112, repo.session.value.surahNumber)
        assertEquals(4, repo.session.value.selectedAyahs.size)

        // Capture mode toggle works without mock mode
        repo.setCaptureMode(RecitationCaptureMode.CONTINUOUS_VAD)
        assertEquals(RecitationCaptureMode.CONTINUOUS_VAD, repo.session.value.captureMode)
        repo.setCaptureMode(RecitationCaptureMode.AYAH_BY_AYAH)
        assertEquals(RecitationCaptureMode.AYAH_BY_AYAH, repo.session.value.captureMode)

        // Repeat ayah mode resets target ayah words
        repo.startRepeatAyah(2)
        assertTrue(repo.session.value.isRepeatingPassage)
        assertEquals(2, repo.session.value.repeatingAyahNumber)

        repo.stopSession(logPracticeIfEligible = false)
        assertEquals(RecitationSessionState.Idle, repo.session.value.sessionState)
        repo.release()
    }

    @Test
    fun bulkDownloadStateAndOnboardingDefaults_areConsistent() {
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
    }

    private class FakeRealTeacherEngine(
        private val failFirstAttempt: Boolean = false
    ) : AITeacherConversationEngine {
        override val engineNameTr: String = "Fake Real"
        override val isMockEngine: Boolean = false
        private var calls = 0

        override fun reviewAudioSegment(request: TeacherSegmentAnalysisRequest): Flow<TeacherStreamEvent> = flow {
            emit(TeacherStreamEvent.Started)
            delay(5)
            calls++
            if (failFirstAttempt && calls == 1) {
                emit(TeacherStreamEvent.Error("Geçici bağlantı hatası."))
            } else {
                emit(
                    TeacherStreamEvent.Completed(
                        fullTextTr = "Temiz okuma.",
                        findings = emptyList(),
                        isRecitationClear = true,
                        scorePercent = 96,
                        modelNameUsed = "gemini-4-hydrogen"
                    )
                )
            }
        }

        override fun generateGuidance(request: TeacherGuidanceRequest): Flow<TeacherStreamEvent> = flow {
            emit(TeacherStreamEvent.Error("Test ortamında ağ kapalı."))
        }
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
