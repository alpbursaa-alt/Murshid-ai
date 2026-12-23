package com.example

import com.example.data.engine.AndroidStreamingAudioRecorder
import com.example.data.engine.ArabicPhoneticMatcher
import com.example.data.engine.ArabicQuranNormalizer
import com.example.data.engine.AudioPreprocessor
import com.example.data.engine.LocalQuranWordTracker
import com.example.data.engine.LocalTeacherGuidanceEngine
import com.example.data.engine.PcmToWavConverter
import com.example.data.engine.VadSegmentDecider
import com.example.data.engine.WhisperBpeTokenizer
import com.example.data.engine.WhisperMelSpectrogramExtractor
import com.example.data.engine.WhisperModelManager
import com.example.data.engine.WhisperModelState
import com.example.data.engine.WhisperOnnxEngine
import com.example.data.engine.WhisperTranscriptionResult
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
import com.example.domain.model.ReciterStyleCategory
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
import kotlin.math.PI
import kotlin.math.sin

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
    fun whisperMelSpectrogramExtractor_producesExpectedShapeAndDetects1kHzTone() {
        val sampleRate = WhisperMelSpectrogramExtractor.SAMPLE_RATE
        val durationSamples = sampleRate // 1 second
        val tone = FloatArray(durationSamples) { i ->
            (0.5 * sin(2.0 * PI * 1000.0 * i / sampleRate)).toFloat()
        }

        val features = WhisperMelSpectrogramExtractor.extractLogMelFeatures(tone)
        assertEquals(WhisperMelSpectrogramExtractor.N_MELS * WhisperMelSpectrogramExtractor.N_FRAMES, features.size)
        assertTrue(features.none { it.isNaN() || it.isInfinite() })

        // Verify frame 50 (middle of 1s tone) peaks clearly around ~1000 Hz (Slaney mel bin ~25-36)
        var peakMel = -1
        var peakVal = Float.NEGATIVE_INFINITY
        for (m in 0 until WhisperMelSpectrogramExtractor.N_MELS) {
            val v = features[m * WhisperMelSpectrogramExtractor.N_FRAMES + 50]
            if (v > peakVal) {
                peakVal = v
                peakMel = m
            }
        }
        assertTrue("Expected 1kHz peak in mid mel bins (got $peakMel)", peakMel in 22..40)

        // Trailing silent region must be strictly lower than the active 1kHz peak
        val silentVal = features[peakMel * WhisperMelSpectrogramExtractor.N_FRAMES + 2000]
        assertTrue(peakVal > silentVal + 0.5f)

        // PCM16 LE conversion sanity
        val pcm = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
            .putShort(16384)
            .putShort(-16384)
            .array()
        val floats = WhisperMelSpectrogramExtractor.pcm16LeToFloatArray(pcm)
        assertEquals(0.5f, floats[0], 0.001f)
        assertEquals(-0.5f, floats[1], 0.001f)
    }

    @Test
    fun whisperBpeTokenizer_decodesArabicUtf8TokensAndSkipsSpecials() {
        // Build byte-to-unicode mapping matching GPT-2/Whisper for UTF-8 bytes of "بِسْمِ"
        val expectedArabic = "بِسْمِ"
        val utf8Bytes = expectedArabic.toByteArray(Charsets.UTF_8)
        val encodedToken = encodeGpt2Bytes(utf8Bytes)

        val json = """
            {
              "model": {
                "vocab": {
                  "$encodedToken": 100
                }
              },
              "added_tokens": [
                {"id": 50257, "content": "<|endoftext|>", "special": true},
                {"id": 50258, "content": "<|startoftranscript|>", "special": true},
                {"id": 50272, "content": "<|ar|>", "special": true},
                {"id": 50359, "content": "<|transcribe|>", "special": true},
                {"id": 50363, "content": "<|notimestamps|>", "special": true}
              ]
            }
        """.trimIndent()

        val tokenizer = WhisperBpeTokenizer.fromJsonString(json)
        val prompt = tokenizer.promptTokenIdsArabic()
        assertEquals(50258L, prompt[0])
        assertEquals(50272L, prompt[1])
        assertEquals(50359L, prompt[2])
        assertEquals(50363L, prompt[3])

        val decoded = tokenizer.decode(listOf(50258, 50272, 100, 50257))
        assertEquals(expectedArabic, decoded)
    }

    @Test
    fun whisperModelManager_specsAndProgressAreConsistent() {
        assertEquals(5, WhisperModelManager.MODEL_FILE_SPECS.size)
        val downloading = WhisperModelState.Downloading(
            downloadedBytes = 53_000_000L,
            totalBytes = 106_000_000L,
            currentFileLabelTr = "Arapça Çözücü (Decoder)",
            fileIndex = 2,
            fileCount = 5
        )
        assertEquals(0.5f, downloading.progressFraction, 0.001f)

        val ready = WhisperModelState.Ready(totalSizeBytes = 106L * 1024L * 1024L)
        assertEquals(106, ready.totalSizeMb)
    }

    @Test
    fun quranReciters_hasVerifiedRecitersMujawwadMuallimAndZeroPaddedUrls() {
        assertEquals(23, QuranReciters.all.size)
        assertEquals(QuranReciters.DEFAULT_RECITER_ID, QuranReciters.byId(null).id)
        assertEquals(QuranReciters.DEFAULT_RECITER_ID, QuranReciters.byId("unknown.id").id)

        // All IDs must be unique for DataStore persistence
        assertEquals(QuranReciters.all.size, QuranReciters.all.map { it.id }.toSet().size)

        // Style categories
        val mujawwad = QuranReciters.byCategory(ReciterStyleCategory.MUJAWWAD)
        val muallim = QuranReciters.byCategory(ReciterStyleCategory.MUALLIM)
        assertEquals(4, mujawwad.size)
        assertEquals(2, muallim.size)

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

        val minshawiMujawwad = QuranReciters.byId("ar.minshawimujawwad")
        assertEquals(ReciterStyleCategory.MUJAWWAD, minshawiMujawwad.styleCategory)
        assertEquals(
            "https://everyayah.com/data/Minshawy_Mujawwad_192kbps/001001.mp3",
            minshawiMujawwad.buildAyahAudioUrl(surahNumber = 1, ayahNumber = 1)
        )

        val husaryMujawwad = QuranReciters.byId("ar.husarymujawwad")
        assertEquals(
            "https://everyayah.com/data/Husary_128kbps_Mujawwad/036001.mp3",
            husaryMujawwad.buildAyahAudioUrl(surahNumber = 36, ayahNumber = 1)
        )

        val husaryMuallim = QuranReciters.byId("ar.husarymuallim")
        assertEquals(ReciterStyleCategory.MUALLIM, husaryMuallim.styleCategory)
        assertEquals(
            "https://everyayah.com/data/Husary_Muallim_128kbps/114001.mp3",
            husaryMuallim.buildAyahAudioUrl(surahNumber = 114, ayahNumber = 1)
        )
    }

    @Test
    fun arabicQuranNormalizer_normalizesDiacriticsDetectsHarakatMismatchAndTajweedReminders() {
        assertEquals("بسم الله الرحمن الرحيم", ArabicQuranNormalizer.normalize("بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ"))
        assertTrue(ArabicQuranNormalizer.similarity("ٱلرَّحْمَٰنِ", "الرحمان") >= 0.90f)
        assertTrue(ArabicQuranNormalizer.similarity("مَٰلِكِ", "مالك") >= 0.90f)

        // Core interior harakat mismatch detected when Whisper outputs diacritics
        val harakatDiff = ArabicQuranNormalizer.hasSignificantHarakatDifference("بِسْمِ", "بَسْمِ")
        assertNotNull(harakatDiff)
        assertTrue(harakatDiff!!.contains("esre"))
        assertTrue(harakatDiff.contains("üstün"))

        // Waqf / final-letter ending differences must NOT trigger false alarms
        assertNull(ArabicQuranNormalizer.hasSignificantHarakatDifference("أَحَدٌ", "أَحَدْ"))

        // Unvocalized ASR output must NOT trigger false harakat warnings
        assertNull(ArabicQuranNormalizer.hasSignificantHarakatDifference("بِسْمِ", "بسم"))

        val qalqalah = ArabicQuranNormalizer.detectTajweedReminderTr("يَلِدْ")
        assertNotNull(qalqalah)
        assertTrue(qalqalah!!.first.contains("Kalkale"))

        val ghunnah = ArabicQuranNormalizer.detectTajweedReminderTr("إِنَّ")
        assertNotNull(ghunnah)
        assertTrue(ghunnah!!.first.contains("Gunne"))

        val daggerAlef = ArabicQuranNormalizer.detectTajweedReminderTr("ٱلرَّحْمَٰنِ")
        assertNotNull(daggerAlef)
        assertTrue(daggerAlef!!.first.contains("Med"))
    }

    @Test
    fun localQuranWordTracker_handlesExactPartialSkipWrongWordHarakatWarningAndSelfCorrection() {
        val tracker = LocalQuranWordTracker()
        val words = listOf(
            AlignedQuranWord(0, 1, 1, 1, "بِسْمِ", status = WordAlignmentStatus.ACTIVE),
            AlignedQuranWord(1, 1, 1, 2, "ٱللَّهِ", status = WordAlignmentStatus.PENDING),
            AlignedQuranWord(2, 1, 1, 3, "ٱلرَّحْمَٰنِ", status = WordAlignmentStatus.PENDING),
            AlignedQuranWord(3, 1, 1, 4, "ٱلرَّحِيمِ", status = WordAlignmentStatus.PENDING)
        )

        val u1 = tracker.processTranscript(
            utteranceId = 1,
            transcriptArabic = "بسم",
            isFinal = false,
            words = words,
            timestampSeconds = 1
        )
        assertEquals(WordAlignmentStatus.RECOGNIZED, u1.updatedWords[0].status)
        assertEquals(1, u1.currentWordGlobalIndex)

        val u2 = tracker.processTranscript(
            utteranceId = 1,
            transcriptArabic = "بسم الله",
            isFinal = false,
            words = u1.updatedWords,
            timestampSeconds = 2
        )
        assertEquals(WordAlignmentStatus.RECOGNIZED, u2.updatedWords[0].status)
        assertEquals(WordAlignmentStatus.RECOGNIZED, u2.updatedWords[1].status)
        assertEquals(2, u2.currentWordGlobalIndex)
        assertEquals(2, u2.newlyRecognizedCount)

        // Skip word 3 => OMITTED
        val u3 = tracker.processTranscript(
            utteranceId = 1,
            transcriptArabic = "بسم الله الرحيم",
            isFinal = true,
            words = u2.updatedWords,
            timestampSeconds = 3
        )
        assertEquals(WordAlignmentStatus.OMITTED, u3.updatedWords[2].status)
        assertEquals(WordAlignmentStatus.RECOGNIZED, u3.updatedWords[3].status)
        assertEquals(75, u3.scorePercent)

        // Self-correction flips word 3 back to RECOGNIZED
        val u4 = tracker.processTranscript(
            utteranceId = 2,
            transcriptArabic = "الرحمن",
            isFinal = true,
            words = u3.updatedWords,
            timestampSeconds = 5
        )
        assertEquals(WordAlignmentStatus.RECOGNIZED, u4.updatedWords[2].status)
        assertEquals(100, u4.scorePercent)

        // 3-tier harakat warning when final vocalized Arabic disagrees on interior vowel
        tracker.reset(0)
        val harakat = tracker.processTranscript(
            utteranceId = 3,
            transcriptArabic = "بَسْمِ",
            isFinal = true,
            words = words,
            timestampSeconds = 6
        )
        assertEquals(WordAlignmentStatus.NEEDS_ATTENTION, harakat.updatedWords[0].status)
        assertEquals(FindingCategory.POSSIBLE_PRONUNCIATION_MISTAKE, harakat.newFindings.first().category)
        assertTrue(harakat.newFindings.first().titleTr.contains("Hareke"))
    }

    @Test
    fun repository_neverSilentlyResetsWhenModelMissingAndSupportsMultiSurah() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val modelManager = WhisperModelManager(context)
        val engine = WhisperOnnxEngine(modelManager)
        val recorder = AndroidStreamingAudioRecorder(context)
        val repo = LiveRecitationRepositoryImpl(
            quranRepository = FakeQuranRepo(mapOf(1 to sampleFatihaAyahs, 112 to sampleIkhlasAyahs)),
            learningProgressRepository = FakeProgressRepo(),
            audioRecorder = recorder,
            whisperModelManager = modelManager,
            whisperOnnxEngine = engine,
            referenceRecitationProvider = FakeRefProvider(),
            guidanceEngine = LocalTeacherGuidanceEngine(),
            wordTracker = LocalQuranWordTracker()
        )

        repo.loadSurahRange(surahNumber = 1, startAyah = 1, endAyah = 4)
        assertEquals(4, repo.session.value.selectedAyahs.size)

        // Attempting startSession without model must produce explicit Error (never silent Idle reset!)
        repo.startSession()
        assertTrue(repo.session.value.sessionState is RecitationSessionState.Error)
        assertTrue((repo.session.value.sessionState as RecitationSessionState.Error).messageTr.contains("Whisper"))

        repo.clearError()
        assertEquals(RecitationSessionState.Idle, repo.session.value.sessionState)

        // Multi-surah switching works cleanly
        repo.loadSurahRange(surahNumber = 112, startAyah = 1, endAyah = null)
        assertEquals(112, repo.session.value.surahNumber)
        assertEquals(4, repo.session.value.selectedAyahs.size)

        repo.setCaptureMode(RecitationCaptureMode.AYAH_BY_AYAH)
        assertEquals(RecitationCaptureMode.AYAH_BY_AYAH, repo.session.value.captureMode)
        repo.startRepeatAyah(2)
        assertTrue(repo.session.value.isRepeatingPassage)
        repo.release()
    }

    @Test
    fun localTeacherGuidanceEngine_mentionsWhisperOfflineEngine() = runTest {
        val engine = LocalTeacherGuidanceEngine()
        assertFalse(engine.isMockEngine)
        assertTrue(engine.engineNameTr.contains("Whisper"))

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
    fun pcmToWavAndVadAndMerger_remainValid() {
        val pcm = ByteArray(320) { (it % 127).toByte() }
        val wav = PcmToWavConverter.pcmToWav(pcm, sampleRateHz = 16_000, channels = 1, bitsPerSample = 16)
        assertEquals(44 + pcm.size, wav.size)
        assertEquals("RIFF", String(wav, 0, 4))

        val vad = VadSegmentDecider(38.0, 1_400L, 900L, 12_000L)
        assertFalse(vad.onFrame(52.0, 1_500L))
        assertTrue(vad.onFrame(20.0, 950L))

        val words = listOf(
            AlignedQuranWord(0, 1, 1, 1, "بِسْمِ", status = WordAlignmentStatus.ACTIVE),
            AlignedQuranWord(1, 1, 1, 2, "ٱللَّهِ", status = WordAlignmentStatus.PENDING)
        )
        val applied = WordAssessmentMerger.applyToAyah(
            words, 1,
            listOf(WordAssessment(1, "بِسْمِ", "بِسْمِ", WordAlignmentStatus.RECOGNIZED))
        )
        assertEquals(WordAlignmentStatus.RECOGNIZED, applied[0].status)

        val progress = BulkDownloadState.Downloading(57, 114, 58, "Mücâdele", 10)
        assertEquals(0.5f, progress.progressFraction, 0.001f)
        val defaults = AppPreferences()
        assertEquals(QuranReciters.DEFAULT_RECITER_ID, defaults.selectedReciterId)
        assertTrue(defaults.autoPlayNextAyah)
        assertFalse(defaults.autoAdvanceNextSurah)
        assertEquals(1.0f, defaults.playbackSpeed, 0.001f)
    }

    @Test
    fun audioPreprocessor_removesDcOffsetNormalizesQuietSpeechAndKeepsSilenceLow() {
        val sampleRate = 16_000
        // Quiet 440Hz tone shifted by a strong +0.25 DC offset
        val quietWithDc = FloatArray(sampleRate) { i ->
            0.25f + (0.04 * sin(2.0 * PI * 440.0 * i / sampleRate)).toFloat()
        }
        val processed = AudioPreprocessor.process(quietWithDc)
        val meanAfter = processed.average()
        val rmsAfter = kotlin.math.sqrt(processed.map { (it * it).toDouble() }.average()).toFloat()
        val peakAfter = processed.maxOf { kotlin.math.abs(it) }

        assertTrue("DC offset should be removed (mean=$meanAfter)", kotlin.math.abs(meanAfter) < 0.015)
        assertTrue("Quiet speech should be boosted by AGC (rms=$rmsAfter)", rmsAfter > 0.05f)
        assertTrue("Peak must stay limited <= 0.95f (peak=$peakAfter)", peakAfter <= 0.951f)

        // Very low noise floor stays suppressed by gate and never gets amplified
        val silence = FloatArray(sampleRate) { 0.002f * if (it % 2 == 0) 1f else -1f }
        val processedSilence = AudioPreprocessor.process(silence)
        val silenceRms = kotlin.math.sqrt(processedSilence.map { (it * it).toDouble() }.average()).toFloat()
        assertTrue("Silence should remain muted (rms=$silenceRms)", silenceRms < 0.005f)
    }

    @Test
    fun arabicPhoneticMatcher_detectsMakharijSwapsAndScoresUnrelatedWordsLow() {
        // Short emphatic swap: قُلْ vs كُلْ
        val qafKaf = ArabicPhoneticMatcher.match("قُلْ", "كُلْ")
        val qafKafRaw = ArabicQuranNormalizer.similarity("قُلْ", "كُلْ")
        assertTrue(qafKaf.similarity > qafKafRaw)
        assertNotNull(qafKaf.makhrajTipTr)
        assertTrue(qafKaf.makhrajTipTr!!.contains("ق"))

        // Long emphatic swap: ٱلصِّرَٰطَ vs السراط
        val sadSin = ArabicPhoneticMatcher.match("ٱلصِّرَٰطَ", "السراط")
        assertNotNull(sadSin.makhrajTipTr)
        assertTrue(sadSin.makhrajTipTr!!.contains("ص"))

        // Emphatic swap: ط vs ت
        val taSwap = ArabicPhoneticMatcher.match("طَبَعَ", "تبع")
        assertNotNull(taSwap.makhrajTipTr)
        assertTrue(taSwap.makhrajTipTr!!.contains("ط"))

        // Unrelated words stay low without makhraj tip
        val unrelated = ArabicPhoneticMatcher.match("بِسْمِ", "خَشَعَ")
        assertTrue(unrelated.similarity < 0.45f)
        assertNull(unrelated.makhrajTipTr)
    }

    @Test
    fun whisperBpeTokenizer_promptWithContextPrependsStartOfPrevAndCapsTokens() {
        val tokBism = encodeGpt2Bytes("بِسْمِ".toByteArray(Charsets.UTF_8))
        val tokAllah = encodeGpt2Bytes("ٱللَّهِ".toByteArray(Charsets.UTF_8))
        val tokSpace = encodeGpt2Bytes(" ".toByteArray(Charsets.UTF_8))

        val json = """
            {
              "model": {
                "vocab": {
                  "$tokBism": 100,
                  "$tokSpace": 101,
                  "$tokAllah": 102
                }
              },
              "added_tokens": [
                {"id": 50257, "content": "<|endoftext|>", "special": true},
                {"id": 50258, "content": "<|startoftranscript|>", "special": true},
                {"id": 50272, "content": "<|ar|>", "special": true},
                {"id": 50359, "content": "<|transcribe|>", "special": true},
                {"id": 50361, "content": "<|startofprev|>", "special": true},
                {"id": 50363, "content": "<|notimestamps|>", "special": true}
              ]
            }
        """.trimIndent()

        val tokenizer = WhisperBpeTokenizer.fromJsonString(json)

        // Blank context falls back cleanly to standard 4-token prompt
        val fallbackPrompt = tokenizer.promptTokenIdsArabicWithContext("   ")
        assertEquals(4, fallbackPrompt.size)
        assertEquals(50258L, fallbackPrompt[0])

        // Verified context prepends <|startofprev|> followed by context tokens and then the standard 4-token header
        val ctxPrompt = tokenizer.promptTokenIdsArabicWithContext("بِسْمِ ٱللَّهِ", maxContextTokens = 24)
        assertEquals(8, ctxPrompt.size)
        assertEquals(50361L, ctxPrompt[0])
        assertEquals(100L, ctxPrompt[1])
        assertEquals(101L, ctxPrompt[2])
        assertEquals(102L, ctxPrompt[3])
        assertEquals(50258L, ctxPrompt[4])
        assertEquals(50272L, ctxPrompt[5])
        assertEquals(50359L, ctxPrompt[6])
        assertEquals(50363L, ctxPrompt[7])

        // Token cap is strictly enforced
        val capped = tokenizer.promptTokenIdsArabicWithContext("بِسْمِ ٱللَّهِ", maxContextTokens = 2)
        assertEquals(1 + 2 + 4, capped.size)
        assertEquals(50361L, capped[0])
    }

    @Test
    fun localQuranWordTracker_flagsShortAndLongMakharijSwapsWithTurkishTips() {
        val tracker = LocalQuranWordTracker()

        // Short word swap: قُلْ -> كُلْ
        val shortWords = listOf(
            AlignedQuranWord(0, 112, 1, 1, "قُلْ", status = WordAlignmentStatus.ACTIVE)
        )
        val shortRes = tracker.processTranscript(
            utteranceId = 1,
            transcriptArabic = "كل",
            isFinal = true,
            words = shortWords,
            timestampSeconds = 1
        )
        assertEquals(WordAlignmentStatus.NEEDS_ATTENTION, shortRes.updatedWords[0].status)
        assertEquals(FindingCategory.POSSIBLE_PRONUNCIATION_MISTAKE, shortRes.newFindings.first().category)
        assertTrue(shortRes.newFindings.first().titleTr.contains("Mahreç"))
        assertTrue(shortRes.newFindings.first().correctionTipTr.contains("ق"))

        // Long word swap (would have passed naive directSim >= 0.78 without makhraj check): ٱلصِّرَٰطَ -> السراط
        tracker.reset(0)
        val longWords = listOf(
            AlignedQuranWord(0, 1, 6, 2, "ٱلصِّرَٰطَ", status = WordAlignmentStatus.ACTIVE)
        )
        val longRes = tracker.processTranscript(
            utteranceId = 2,
            transcriptArabic = "السراط",
            isFinal = true,
            words = longWords,
            timestampSeconds = 2
        )
        assertEquals(WordAlignmentStatus.NEEDS_ATTENTION, longRes.updatedWords[0].status)
        assertEquals(FindingCategory.POSSIBLE_PRONUNCIATION_MISTAKE, longRes.newFindings.first().category)
        assertTrue(longRes.newFindings.first().titleTr.contains("Mahreç"))
        assertTrue(longRes.newFindings.first().correctionTipTr.contains("ص"))
    }

    @Test
    fun whisperMelSpectrogramExtractor_matchesDirectNaiveDftReference() {
        val sampleRate = WhisperMelSpectrogramExtractor.SAMPLE_RATE
        val nFft = WhisperMelSpectrogramExtractor.N_FFT
        val halfFft = nFft / 2
        val hop = WhisperMelSpectrogramExtractor.HOP_LENGTH
        val nMels = WhisperMelSpectrogramExtractor.N_MELS
        val nFrames = WhisperMelSpectrogramExtractor.N_FRAMES

        // Multi-tone signal (440 Hz + 1250 Hz + 3100 Hz)
        val signal = FloatArray(sampleRate / 2) { i ->
            (0.35 * sin(2.0 * PI * 440.0 * i / sampleRate) +
                0.25 * sin(2.0 * PI * 1250.0 * i / sampleRate) +
                0.15 * sin(2.0 * PI * 3100.0 * i / sampleRate)).toFloat()
        }

        val actual = WhisperMelSpectrogramExtractor.extractLogMelFeatures(signal)

        // Independent brute-force 400-point DFT + Slaney Mel filterbank for frame 20
        val frame = 20
        val center = frame * hop
        val windowed = DoubleArray(nFft) { n ->
            val rawIdx = center - halfFft + n
            val s = when {
                rawIdx in signal.indices -> signal[rawIdx].toDouble()
                rawIdx >= signal.size -> 0.0
                else -> if (-rawIdx < signal.size) signal[-rawIdx].toDouble() else 0.0
            }
            val w = 0.5 * (1.0 - kotlin.math.cos(2.0 * PI * n / nFft))
            s * w
        }

        val nFreqs = nFft / 2 + 1
        val refMagSq = DoubleArray(nFreqs) { k ->
            var re = 0.0
            var im = 0.0
            for (n in 0 until nFft) {
                val angle = -2.0 * PI * k * n / nFft
                re += windowed[n] * kotlin.math.cos(angle)
                im += windowed[n] * kotlin.math.sin(angle)
            }
            re * re + im * im
        }

        // Compute global max from actual output (pre-normalization recovery via active bins)
        // Verify relative differences between all 80 mel bins at frame 20 match brute-force DFT
        fun hzToMel(f: Double): Double {
            val fSp = 200.0 / 3.0
            val minLogHz = 1000.0
            val minLogMel = minLogHz / fSp
            val logStep = kotlin.math.ln(6.4) / 27.0
            return if (f >= minLogHz) minLogMel + kotlin.math.ln(f / minLogHz) / logStep else f / fSp
        }
        fun melToHz(m: Double): Double {
            val fSp = 200.0 / 3.0
            val minLogHz = 1000.0
            val minLogMel = minLogHz / fSp
            val logStep = kotlin.math.ln(6.4) / 27.0
            return if (m >= minLogMel) minLogHz * kotlin.math.exp(logStep * (m - minLogMel)) else fSp * m
        }

        val fftFreqs = DoubleArray(nFreqs) { k -> (sampleRate / 2.0) * k / (nFreqs - 1) }
        val minMel = hzToMel(0.0)
        val maxMel = hzToMel(sampleRate / 2.0)
        val hzPts = DoubleArray(nMels + 2) { i -> melToHz(minMel + (maxMel - minMel) * i / (nMels + 1)) }

        val refLog = DoubleArray(nMels) { m ->
            val lower = hzPts[m]
            val c = hzPts[m + 1]
            val upper = hzPts[m + 2]
            val enorm = 2.0 / (upper - lower)
            var energy = 0.0
            for (k in 0 until nFreqs) {
                val f = fftFreqs[k]
                val tri = kotlin.math.max(0.0, kotlin.math.min((f - lower) / (c - lower), (upper - f) / (upper - c)))
                energy += tri * enorm * refMagSq[k]
            }
            kotlin.math.log10(kotlin.math.max(energy, 1e-10))
        }

        val globalMaxRef = refLog.maxOrNull() ?: 0.0
        val clampFloorRef = globalMaxRef - 8.0
        val maxDiff = (0 until nMels).maxOf { m ->
            val refNorm = ((kotlin.math.max(refLog[m], clampFloorRef) + 4.0) / 4.0).toFloat()
            val actNorm = actual[m * nFrames + frame]
            // Only compare active bins clearly above the clamped noise floor (where globalMax across frames could differ slightly)
            if (refLog[m] > globalMaxRef - 6.0) kotlin.math.abs(refNorm - actNorm) else 0f
        }
        assertTrue("Bluestein FFT mel features must match direct 400-pt DFT closely (maxDiff=$maxDiff)", maxDiff < 0.02f)
    }

    @Test
    fun strictMatching_rejectsWrongWordsAndAlefDifferencesWhileKeepingUthmaniDaggerAlef() {
        // Distinct words that differ by alef MUST NOT score >= 0.90!
        assertTrue(ArabicQuranNormalizer.similarity("قَالَ", "قُلْ") < 0.75f)
        assertTrue(ArabicQuranNormalizer.similarity("كَانَ", "كُنْ") < 0.75f)
        assertTrue(ArabicQuranNormalizer.similarity("قَاتَلُوا", "قَتَلُوا") < 0.90f)
        assertTrue(ArabicQuranNormalizer.similarity("لَا", "لِ") < 0.75f)

        // Genuine Uthmani dagger-alef spellings STILL match at 1.0
        assertEquals(1f, ArabicQuranNormalizer.similarity("ٱلرَّحْمَٰنِ", "الرحمان"), 0.001f)
        assertEquals(1f, ArabicQuranNormalizer.similarity("ٱلرَّحْمَٰنِ", "الرحمن"), 0.001f)
        assertEquals(1f, ArabicQuranNormalizer.similarity("مَٰلِكِ", "مالك"), 0.001f)
        assertEquals(1f, ArabicQuranNormalizer.similarity("ٱلْعَٰلَمِينَ", "العالمين"), 0.001f)

        val tracker = LocalQuranWordTracker()

        // Intentionally reading الرجيم instead of الرحيم MUST be flagged RED (WRONG_WORD), never green!
        val rahimWords = listOf(AlignedQuranWord(0, 1, 1, 4, "ٱلرَّحِيمِ", status = WordAlignmentStatus.ACTIVE))
        val rahimRes = tracker.processTranscript(1, "الرجيم", isFinal = true, words = rahimWords, timestampSeconds = 1)
        assertEquals(WordAlignmentStatus.WRONG_WORD, rahimRes.updatedWords[0].status)
        assertEquals(FindingCategory.CONFIRMED_TEXTUAL_MISTAKE, rahimRes.newFindings.first().category)

        // المتقون vs المتقين MUST be flagged RED (WRONG_WORD), never green!
        tracker.reset(0)
        val muttaqinWords = listOf(AlignedQuranWord(0, 2, 2, 4, "لِّلْمُتَّقِينَ", status = WordAlignmentStatus.ACTIVE))
        val muttaqinRes = tracker.processTranscript(2, "للمتقون", isFinal = true, words = muttaqinWords, timestampSeconds = 2)
        assertEquals(WordAlignmentStatus.WRONG_WORD, muttaqinRes.updatedWords[0].status)

        // تؤمنون vs يؤمنون MUST be flagged RED (WRONG_WORD), never green!
        tracker.reset(0)
        val yuminunWords = listOf(AlignedQuranWord(0, 2, 3, 2, "يُؤْمِنُونَ", status = WordAlignmentStatus.ACTIVE))
        val yuminunRes = tracker.processTranscript(3, "تؤمنون", isFinal = true, words = yuminunWords, timestampSeconds = 3)
        assertEquals(WordAlignmentStatus.WRONG_WORD, yuminunRes.updatedWords[0].status)

        // ض/ص swap MUST be flagged AMBER (NEEDS_ATTENTION) with Turkish tip, never green!
        tracker.reset(0)
        val dhallinWords = listOf(AlignedQuranWord(0, 1, 7, 9, "ٱلضَّآلِّينَ", status = WordAlignmentStatus.ACTIVE))
        val dhallinRes = tracker.processTranscript(4, "الصالين", isFinal = true, words = dhallinWords, timestampSeconds = 4)
        assertEquals(WordAlignmentStatus.NEEDS_ATTENTION, dhallinRes.updatedWords[0].status)
        assertTrue(dhallinRes.newFindings.first().titleTr.contains("Mahreç"))

        // Previous wrong word must NOT swallow a correctly read next word
        tracker.reset(0)
        val seqWords = listOf(
            AlignedQuranWord(0, 1, 3, 1, "ٱلرَّحْمَٰنِ", status = WordAlignmentStatus.ACTIVE),
            AlignedQuranWord(1, 1, 3, 2, "ٱلرَّحِيمِ", status = WordAlignmentStatus.PENDING)
        )
        val seq1 = tracker.processTranscript(5, "الرحيم", isFinal = true, words = seqWords, timestampSeconds = 5)
        // Word 0 skipped -> OMITTED, word 1 -> RECOGNIZED (via lookahead, exact match)
        assertEquals(WordAlignmentStatus.OMITTED, seq1.updatedWords[0].status)
        assertEquals(WordAlignmentStatus.RECOGNIZED, seq1.updatedWords[1].status)
    }

    @Test
    fun audioPreprocessor_hasSmoothGainTransitionsWithoutBlockStepping() {
        val sampleRate = 16_000
        // Smooth burst transitioning from quiet (0.004) to speech level (0.05) across 320-sample boundary
        val burst = FloatArray(sampleRate) { i ->
            val amp = if (i < 320) 0.004f else 0.05f
            (amp * sin(2.0 * PI * 300.0 * i / sampleRate)).toFloat()
        }
        val processed = AudioPreprocessor.process(burst)
        // Check sample-to-sample continuity around the 320-sample boundary (no zipper step spike)
        val maxStep = (300..340).maxOf { i -> kotlin.math.abs(processed[i] - processed[i - 1]) }
        assertTrue("Gain transition across 20ms frame boundary must stay smooth (maxStep=$maxStep)", maxStep < 0.08f)
    }

    private fun encodeGpt2Bytes(bytes: ByteArray): String {
        val bs = mutableListOf<Int>()
        for (b in '!'.code..'~'.code) bs.add(b)
        for (b in 0xA1..0xAC) bs.add(b)
        for (b in 0xAE..0xFF) bs.add(b)
        val cs = bs.toMutableList()
        var n = 0
        for (b in 0..255) {
            if (b !in bs) {
                bs.add(b)
                cs.add(256 + n)
                n++
            }
        }
        val map = bs.indices.associate { bs[it].toByte() to cs[it].toChar() }
        return buildString {
            bytes.forEach { append(map[it]) }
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
        override fun observeAyahs(surahNumber: Int): Flow<List<Ayah>> = flowOf(ayahsBySurah[surahNumber].orEmpty())
        override suspend fun loadSurahAyahs(surahNumber: Int, forceRefresh: Boolean): DataResult<List<Ayah>> {
            val data = ayahsBySurah[surahNumber].orEmpty()
            return if (data.isNotEmpty()) DataResult.Success(data) else DataResult.Error("Bulunamadı")
        }
        override fun observeWordsForAyah(surahNumber: Int, ayahNumber: Int): Flow<List<QuranWord>> = flowOf(emptyList())
        override fun observeTajweedAnnotationsForAyah(surahNumber: Int, ayahNumber: Int): Flow<List<TajweedAnnotation>> = flowOf(emptyList())
        override fun observeRecitationReferencesForSurah(surahNumber: Int): Flow<List<RecitationReference>> = flowOf(emptyList())
        override fun observeDatabaseStatus(): Flow<QuranDatabaseStatus> = flowOf(QuranDatabaseStatus())
        override fun observeCachedSurahNumbers(): Flow<Set<Int>> = flowOf(ayahsBySurah.keys)
        override suspend fun downloadAllSurahsForOffline(onProgress: (BulkDownloadState) -> Unit): BulkDownloadState =
            BulkDownloadState.Completed(0, ayahsBySurah.size)
        override suspend fun importBundledTestDataset(): DataResult<DatasetImportSummary> =
            DataResult.Success(DatasetImportSummary("Test", 1, 7, 0, true))
        override suspend fun importQuranDatasetJson(rawJson: String): DataResult<DatasetImportSummary> = DataResult.Error("Not used")
        override suspend fun importRecitationMetadataJson(rawJson: String): DataResult<RecitationImportSummary> = DataResult.Error("Not used")
        override fun observeBookmarks(): Flow<List<ReadingBookmark>> = flowOf(emptyList())
        override suspend fun toggleBookmark(surahNumber: Int, ayahNumber: Int, surahNameTurkish: String, previewArabic: String, noteTr: String?) = Unit
    }

    private class FakeProgressRepo : LearningProgressRepository {
        override fun observeRecentSessions(limit: Int): Flow<List<PracticeSession>> = flowOf(emptyList())
        override fun observeDailyGoal(): Flow<DailyGoal> = MutableStateFlow(DailyGoal())
        override fun observeLearningSummary(): Flow<LearningSummary> = flowOf(
            LearningSummary(0, 0, 0, 0, 0, 10, 0, emptyList(), emptyList(), emptyList())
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
