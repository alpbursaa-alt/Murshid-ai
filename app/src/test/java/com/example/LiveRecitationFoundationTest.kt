package com.example

import com.example.data.engine.AndroidStreamingAudioRecorder
import com.example.data.engine.MockAiTeacherConversationEngine
import com.example.data.engine.MockQuranSpeechRecognitionEngine
import com.example.data.engine.MockWordAlignmentEngine
import com.example.data.engine.PcmToWavConverter
import com.example.data.engine.PendingPhoneticAnalysisEngine
import com.example.data.engine.PendingSpecializedQuranSpeechEngine
import com.example.data.engine.PendingTajweedAssessmentEngine
import com.example.data.engine.PendingWordAlignmentEngine
import com.example.data.repository.LiveRecitationRepositoryImpl
import com.example.domain.engine.AITeacherConversationEngine
import com.example.domain.engine.ReferenceRecitationProvider
import com.example.domain.engine.TeacherGuidanceRequest
import com.example.domain.engine.TeacherSegmentAnalysisRequest
import com.example.domain.engine.TeacherStreamEvent
import com.example.domain.model.AlignedQuranWord
import com.example.domain.model.AnalysisMode
import com.example.domain.model.AudioSegment
import com.example.domain.model.Ayah
import com.example.domain.model.DataResult
import com.example.domain.model.DatasetImportSummary
import com.example.domain.model.FindingCategory
import com.example.domain.model.PracticeSession
import com.example.domain.model.PracticeType
import com.example.domain.model.DailyGoal
import com.example.domain.model.LearningSummary
import com.example.domain.model.QuranDatabaseStatus
import com.example.domain.model.QuranWord
import com.example.domain.model.ReadingBookmark
import com.example.domain.model.RecitationImportSummary
import com.example.domain.model.RecitationReference
import com.example.domain.model.RecitationSessionState
import com.example.domain.model.Surah
import com.example.domain.model.TajweedAnnotation
import com.example.domain.model.WordAlignmentStatus
import com.example.domain.repository.LearningProgressRepository
import com.example.domain.repository.QuranRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        assertEquals(1.toShort(), bb.getShort(20)) // PCM format
        assertEquals(1.toShort(), bb.getShort(22)) // mono
        assertEquals(16_000, bb.getInt(24))
        assertEquals(pcm.size, bb.getInt(40))
    }

    @Test
    fun findingCategoryTaxonomy_hasAllSixCategoriesAndOnlyTextualIsConfirmed() {
        assertEquals(6, FindingCategory.entries.size)
        val confirmed = FindingCategory.entries.filter { it.isConfirmedMistake }
        assertEquals(listOf(FindingCategory.CONFIRMED_TEXTUAL_MISTAKE), confirmed)
    }

    @Test
    fun pendingSpecializedEngines_doNotClaimConfirmedMistakesOrMockData() = runTest {
        val speechEngine = PendingSpecializedQuranSpeechEngine()
        val phoneticEngine = PendingPhoneticAnalysisEngine()
        val tajweedEngine = PendingTajweedAssessmentEngine()

        assertFalse(speechEngine.isProductionValidated)
        assertFalse(phoneticEngine.isProductionValidated)
        assertFalse(tajweedEngine.isProductionValidated)

        val quietSegment = AudioSegment(0, ByteArray(10), ByteArray(54), 1000L, 0, 22f, isLikelyNoise = true)
        val speechRes = speechEngine.recognizeSegment(quietSegment, sampleFatihaAyahs.take(1))
        assertFalse(speechRes.isComplete)
        assertFalse(speechRes.isMockData)

        val noiseRes = phoneticEngine.analyzePhonetics(quietSegment, sampleFatihaAyahs.first(), emptyList())
        assertEquals(FindingCategory.BACKGROUND_NOISE, noiseRes.findings.first().category)
        assertFalse(noiseRes.findings.first().isMockData)

        val voicedSegment = AudioSegment(1, ByteArray(10), ByteArray(54), 3000L, 3, 55f, isLikelyNoise = false)
        val incompleteRes = phoneticEngine.analyzePhonetics(voicedSegment, sampleFatihaAyahs.first(), emptyList())
        assertEquals(FindingCategory.INCOMPLETE_ANALYSIS, incompleteRes.findings.first().category)
        assertFalse(incompleteRes.findings.first().category.isConfirmedMistake)
    }

    @Test
    fun mockTeacherEngine_marksEveryFindingAsMockAndCyclesAllCategories() = runTest {
        val mockEngine = MockAiTeacherConversationEngine()
        assertTrue(mockEngine.isMockEngine)

        val observedCategories = mutableSetOf<FindingCategory>()
        for (i in 0 until FindingCategory.entries.size) {
            val seg = AudioSegment(i, ByteArray(0), ByteArray(0), 3000L, i * 3, 55f, false)
            val events = mockEngine.reviewAudioSegment(
                TeacherSegmentAnalysisRequest(
                    segment = seg,
                    surahNameTr = "Fâtiha",
                    expectedAyahs = sampleFatihaAyahs.take(2),
                    activeAyah = sampleFatihaAyahs.first(),
                    specializedFindings = emptyList(),
                    isRepeatingPassage = false
                )
            ).toList()
            val completed = events.filterIsInstance<TeacherStreamEvent.Completed>().single()
            assertTrue(completed.findings.all { it.isMockData })
            observedCategories.addAll(completed.findings.map { it.category })
        }

        assertEquals(FindingCategory.entries.toSet(), observedCategories)
    }

    @Test
    fun mockAlignmentEngine_progressesWordStatuses() = runTest {
        val alignEngine = MockWordAlignmentEngine()
        val words = listOf(
            AlignedQuranWord(0, 1, 1, 1, "بِسْمِ", WordAlignmentStatus.ACTIVE),
            AlignedQuranWord(1, 1, 1, 2, "ٱللَّهِ", WordAlignmentStatus.PENDING),
            AlignedQuranWord(2, 1, 1, 3, "ٱلرَّحْمَٰنِ", WordAlignmentStatus.PENDING),
            AlignedQuranWord(3, 1, 1, 4, "ٱلرَّحِيمِ", WordAlignmentStatus.PENDING)
        )
        val out = alignEngine.alignRecognizedWords(emptyList(), words, 3)
        assertTrue(out.updatedWords[0].status != WordAlignmentStatus.ACTIVE)
        assertEquals(2, out.currentWordGlobalIndex)
        assertEquals(WordAlignmentStatus.ACTIVE, out.updatedWords[2].status)
    }

    @Test
    fun repository_supportsRangeLoadingModeSwitchAndPauseResumeStop() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val repo = LiveRecitationRepositoryImpl(
            quranRepository = FakeQuranRepo(sampleFatihaAyahs),
            learningProgressRepository = FakeProgressRepo(),
            audioRecorder = AndroidStreamingAudioRecorder(context),
            referenceRecitationProvider = FakeRefProvider(),
            realSpeechEngine = PendingSpecializedQuranSpeechEngine(),
            realAlignmentEngine = PendingWordAlignmentEngine(),
            realPhoneticEngine = PendingPhoneticAnalysisEngine(),
            realTajweedEngine = PendingTajweedAssessmentEngine(),
            realTeacherEngine = FakeRealTeacherEngine(),
            mockSpeechEngine = MockQuranSpeechRecognitionEngine(),
            mockAlignmentEngine = MockWordAlignmentEngine(),
            mockTeacherEngine = MockAiTeacherConversationEngine()
        )

        repo.loadAlFatihaRange(startAyah = 1, endAyah = 4)
        assertEquals(4, repo.session.value.selectedAyahs.size)
        assertEquals(1, repo.session.value.startAyah)
        assertEquals(4, repo.session.value.endAyah)
        assertTrue(repo.session.value.alignedWords.isNotEmpty())

        repo.setAnalysisMode(AnalysisMode.UI_TEST_MOCK)
        assertEquals(AnalysisMode.UI_TEST_MOCK, repo.session.value.mode)

        repo.startSession()
        assertEquals(RecitationSessionState.Listening, repo.session.value.sessionState)

        repo.pauseSession()
        assertEquals(RecitationSessionState.Paused, repo.session.value.sessionState)

        repo.resumeSession()
        assertEquals(RecitationSessionState.Listening, repo.session.value.sessionState)

        repo.startRepeatAyah(2)
        assertTrue(repo.session.value.isRepeatingPassage)
        assertEquals(2, repo.session.value.repeatingAyahNumber)

        repo.stopSession(logPracticeIfEligible = false)
        assertEquals(RecitationSessionState.Idle, repo.session.value.sessionState)
        repo.release()
    }

    private class FakeRealTeacherEngine : AITeacherConversationEngine {
        override val engineNameTr: String = "Fake Real"
        override val isMockEngine: Boolean = false
        override fun reviewAudioSegment(request: TeacherSegmentAnalysisRequest): Flow<TeacherStreamEvent> = flow {
            emit(TeacherStreamEvent.Error("Test ortamında ağ kapalı."))
        }
        override fun generateGuidance(request: TeacherGuidanceRequest): Flow<TeacherStreamEvent> = flow {
            emit(TeacherStreamEvent.Error("Test ortamında ağ kapalı."))
        }
    }

    private class FakeRefProvider : ReferenceRecitationProvider {
        override suspend fun getReferenceForAyah(surahNumber: Int, ayahNumber: Int): RecitationReference? = null
        override suspend fun getReferencesForSurah(surahNumber: Int): List<RecitationReference> = emptyList()
    }

    private class FakeQuranRepo(private val ayahs: List<Ayah>) : QuranRepository {
        override fun observeSurahs(): Flow<List<Surah>> = flowOf(emptyList())
        override suspend fun refreshSurahs(force: Boolean): DataResult<List<Surah>> = DataResult.Success(emptyList())
        override fun observeAyahs(surahNumber: Int): Flow<List<Ayah>> = flowOf(ayahs)
        override suspend fun loadSurahAyahs(surahNumber: Int, forceRefresh: Boolean): DataResult<List<Ayah>> = DataResult.Success(ayahs)
        override fun observeWordsForAyah(surahNumber: Int, ayahNumber: Int): Flow<List<QuranWord>> = flowOf(emptyList())
        override fun observeTajweedAnnotationsForAyah(surahNumber: Int, ayahNumber: Int): Flow<List<TajweedAnnotation>> = flowOf(emptyList())
        override fun observeRecitationReferencesForSurah(surahNumber: Int): Flow<List<RecitationReference>> = flowOf(emptyList())
        override fun observeDatabaseStatus(): Flow<QuranDatabaseStatus> = flowOf(QuranDatabaseStatus())
        override suspend fun importBundledTestDataset(): DataResult<DatasetImportSummary> =
            DataResult.Success(DatasetImportSummary("Test", 1, ayahs.size, 0, true))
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
