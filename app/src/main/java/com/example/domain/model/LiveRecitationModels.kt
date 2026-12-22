package com.example.domain.model

enum class RecitationCaptureMode(
    val labelTr: String,
    val shortLabelTr: String,
    val descriptionTr: String
) {
    AYAH_BY_AYAH(
        labelTr = "Ayet Bazlı Pratik",
        shortLabelTr = "Ayet Bazlı",
        descriptionTr = "Tek ayet üzerinde okuyun; her kelime anlık işaretlenir ve 'Bitir' dediğinizde özet çıkarılır."
    ),
    CONTINUOUS_VAD(
        labelTr = "Canlı Takip (Tarteel Tarzı)",
        shortLabelTr = "Canlı Takip",
        descriptionTr = "Ayetten ayete kesintisiz takip eder; doğru kelimeler yeşile, atlanan/hatalı kelimeler kırmızıya döner."
    )
}

enum class ActiveEngineMode(val labelTr: String, val badgeTr: String) {
    NONE("Model Kurulumu Gerekli", "Model Yok"),
    WHISPER_ONLY("Whisper Base Kur’an", "Tek Model • Whisper"),
    FASTCONFORMER_ONLY("Tilawi FastConformer", "Tek Model • Tilawi"),
    DUAL_REFEREE("Hakem Modu (Tilawi + Whisper)", "Çift Model Hakem")
}

sealed class RecitationSessionState(
    val labelTr: String,
    val isActiveCapture: Boolean
) {
    data object Idle : RecitationSessionState("Hazır", false)
    data object Connecting : RecitationSessionState("Bağlanıyor...", false)
    data object Listening : RecitationSessionState("Dinliyor", true)
    data object Paused : RecitationSessionState("Duraklatıldı", false)
    data object AnalyzingSegment : RecitationSessionState("Analiz Ediliyor...", true)
    data object Completed : RecitationSessionState("Tamamlandı", false)
    data class Error(val messageTr: String) : RecitationSessionState("Hata", false)
}

enum class FindingCategory(
    val labelTr: String,
    val shortLabelTr: String,
    val isConfirmedMistake: Boolean
) {
    CORRECT_RECITATION(
        labelTr = "Doğru Okuma",
        shortLabelTr = "Doğru",
        isConfirmedMistake = false
    ),
    CONFIRMED_TEXTUAL_MISTAKE(
        labelTr = "Doğrulanmış Metin Hatası",
        shortLabelTr = "Metin Hatası",
        isConfirmedMistake = true
    ),
    POSSIBLE_PRONUNCIATION_MISTAKE(
        labelTr = "Olası Telaffuz Hatası",
        shortLabelTr = "Olası Telaffuz",
        isConfirmedMistake = false
    ),
    POTENTIAL_TAJWEED_MISTAKE(
        labelTr = "Muhtemel Tecvid Hatası",
        shortLabelTr = "Muhtemel Tecvid",
        isConfirmedMistake = false
    ),
    UNCERTAIN_AUDIO(
        labelTr = "Belirsiz Ses",
        shortLabelTr = "Belirsiz Ses",
        isConfirmedMistake = false
    ),
    BACKGROUND_NOISE(
        labelTr = "Arka Plan Gürültüsü",
        shortLabelTr = "Gürültü",
        isConfirmedMistake = false
    ),
    INCOMPLETE_ANALYSIS(
        labelTr = "Eksik Analiz",
        shortLabelTr = "Eksik Analiz",
        isConfirmedMistake = false
    )
}

data class RecitationFinding(
    val id: String,
    val timestampSeconds: Int,
    val surahNumber: Int,
    val ayahNumber: Int,
    val wordIndex: Int? = null, // 1-based index in ayah
    val wordArabic: String? = null,
    val expectedWordArabic: String? = null,
    val heardWordArabic: String? = null,
    val category: FindingCategory,
    val confidenceLabelTr: String,
    val titleTr: String,
    val explanationTr: String,
    val correctionTipTr: String,
    val ruleNameTr: String? = null,
    val sourceLabelTr: String,
    val isMockData: Boolean = false
)

enum class WordAlignmentStatus {
    PENDING,
    ACTIVE,
    RECOGNIZED,
    OMITTED,
    WRONG_WORD,
    NEEDS_ATTENTION,
    UNCERTAIN
}

data class WordAssessment(
    val wordIndexInAyah: Int, // 1-based
    val expectedWordArabic: String,
    val heardWordArabic: String? = null,
    val status: WordAlignmentStatus,
    val noteTr: String? = null
)

data class AlignedQuranWord(
    val globalIndex: Int,
    val surahNumber: Int,
    val ayahNumber: Int,
    val wordIndexInAyah: Int,
    val textArabicUthmani: String,
    val heardWordArabic: String? = null,
    val status: WordAlignmentStatus = WordAlignmentStatus.PENDING
)

data class AudioSegment(
    val segmentIndex: Int,
    val pcm16kMonoBytes: ByteArray,
    val wavBytes: ByteArray,
    val durationMs: Long,
    val startOffsetSeconds: Int,
    val rmsDecibels: Float,
    val isLikelyNoise: Boolean,
    val targetAyahNumber: Int? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AudioSegment) return false
        return segmentIndex == other.segmentIndex &&
            durationMs == other.durationMs &&
            startOffsetSeconds == other.startOffsetSeconds &&
            rmsDecibels == other.rmsDecibels &&
            isLikelyNoise == other.isLikelyNoise &&
            targetAyahNumber == other.targetAyahNumber &&
            pcm16kMonoBytes.contentEquals(other.pcm16kMonoBytes) &&
            wavBytes.contentEquals(other.wavBytes)
    }

    override fun hashCode(): Int {
        var result = segmentIndex
        result = 31 * result + pcm16kMonoBytes.contentHashCode()
        result = 31 * result + wavBytes.contentHashCode()
        result = 31 * result + durationMs.hashCode()
        result = 31 * result + startOffsetSeconds
        result = 31 * result + rmsDecibels.hashCode()
        result = 31 * result + isLikelyNoise.hashCode()
        result = 31 * result + (targetAyahNumber ?: 0)
        return result
    }
}

enum class TeacherMessageRole {
    TEACHER,
    LEARNER,
    SYSTEM
}

data class TeacherChatMessage(
    val id: String,
    val role: TeacherMessageRole,
    val textTr: String,
    val timestampSeconds: Int,
    val isMockData: Boolean = false
)

data class LiveRecitationSessionSnapshot(
    val captureMode: RecitationCaptureMode = RecitationCaptureMode.CONTINUOUS_VAD,
    val sessionState: RecitationSessionState = RecitationSessionState.Idle,
    val surahNumber: Int = 1,
    val surahNameTr: String = "Fâtiha",
    val startAyah: Int = 1,
    val endAyah: Int = 7,
    val availableSurahs: List<Surah> = emptyList(),
    val cachedSurahNumbers: Set<Int> = emptySet(),
    val isLoadingSurahs: Boolean = false,
    val allAvailableAyahs: List<Ayah> = emptyList(),
    val selectedAyahs: List<Ayah> = emptyList(),
    val alignedWords: List<AlignedQuranWord> = emptyList(),
    val currentAyahIndex: Int = 0,
    val currentWordGlobalIndex: Int = -1,
    val elapsedSeconds: Int = 0,
    val telemetryLevels: List<Float> = List(28) { 0.06f },
    val decibels: Float = 0f,
    val processedSegmentCount: Int = 0,
    val pendingQueueCount: Int = 0,
    val findings: List<RecitationFinding> = emptyList(),
    val teacherStreamText: String = "",
    val isTeacherResponding: Boolean = false,
    val teacherMessages: List<TeacherChatMessage> = emptyList(),
    val lastHeardTranscriptArabic: String? = null,
    val lastScorePercent: Int? = null,
    val lastResultSummaryTr: String? = null,
    val lastResultWasClear: Boolean = false,
    val analyzedByModelName: String? = null,
    val activeEngineMode: ActiveEngineMode = ActiveEngineMode.NONE,
    val refereeSummaryTr: String? = null,
    val lastFastConfidencePercent: Int? = null,
    val lastFailedSegment: AudioSegment? = null,
    val lastErrorMessageTr: String? = null,
    val isRepeatingPassage: Boolean = false,
    val repeatingAyahNumber: Int? = null,
    val connectionStatusTr: String = "Hazır • Yerel Kelime Takibi (Çevrimdışı)",
    val isLoadingAyahs: Boolean = false,
    val dataErrorTr: String? = null
) {
    val currentAyah: Ayah?
        get() = selectedAyahs.getOrNull(currentAyahIndex)

    val canRetryLastSegment: Boolean
        get() = lastFailedSegment != null && !sessionState.isActiveCapture

    val mistakeCount: Int
        get() = alignedWords.count {
            it.status == WordAlignmentStatus.OMITTED || it.status == WordAlignmentStatus.WRONG_WORD
        }

    val cautionCount: Int
        get() = alignedWords.count {
            it.status == WordAlignmentStatus.NEEDS_ATTENTION
        }

    val correctWordCount: Int
        get() = alignedWords.count { it.status == WordAlignmentStatus.RECOGNIZED }

    val progressFraction: Float
        get() {
            if (alignedWords.isEmpty()) return 0f
            val completed = alignedWords.count {
                it.status != WordAlignmentStatus.PENDING && it.status != WordAlignmentStatus.ACTIVE
            }
            return (completed.toFloat() / alignedWords.size.toFloat()).coerceIn(0f, 1f)
        }
}
