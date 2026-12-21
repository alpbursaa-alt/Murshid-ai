package com.example.domain.model

enum class AnalysisMode(
    val labelTr: String,
    val shortLabelTr: String,
    val descriptionTr: String
) {
    FIREBASE_AI_LOGIC(
        labelTr = "Gerçek AI (Firebase AI Logic)",
        shortLabelTr = "Gerçek AI",
        descriptionTr = "Mikrofon ses parçaları Firebase AI Logic üzerinden güvenli biçimde analiz edilir. Belirsiz sonuçlar kesin hata olarak işaretlenmez."
    ),
    UI_TEST_MOCK(
        labelTr = "UI Test / Demo (Örnek Veri)",
        shortLabelTr = "Test / Demo",
        descriptionTr = "Arayüz testleri için ayrılmış simülasyon modudur. Gerçek mikrofon analizi yapmaz; örnek bulgular 'TEST' etiketiyle gösterilir."
    )
}

sealed class RecitationSessionState(
    val labelTr: String,
    val isActiveCapture: Boolean
) {
    data object Idle : RecitationSessionState("Hazır", false)
    data object Connecting : RecitationSessionState("Bağlanıyor...", false)
    data object Listening : RecitationSessionState("Dinliyor", true)
    data object Paused : RecitationSessionState("Duraklatıldı", false)
    data object AnalyzingSegment : RecitationSessionState("Bölüm İnceleniyor...", true)
    data object Completed : RecitationSessionState("Tamamlandı", false)
    data class Error(val messageTr: String) : RecitationSessionState("Hata", false)
}

/**
 * Six-category finding taxonomy ensuring uncertain predictions, noise, or incomplete analysis
 * are never presented as confirmed mistakes.
 */
enum class FindingCategory(
    val labelTr: String,
    val shortLabelTr: String,
    val isConfirmedMistake: Boolean
) {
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
    val wordIndex: Int? = null,
    val wordArabic: String? = null,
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
    NEEDS_ATTENTION,
    UNCERTAIN
}

data class AlignedQuranWord(
    val globalIndex: Int,
    val surahNumber: Int,
    val ayahNumber: Int,
    val wordIndexInAyah: Int,
    val textArabicUthmani: String,
    val status: WordAlignmentStatus = WordAlignmentStatus.PENDING
)

data class AudioSegment(
    val segmentIndex: Int,
    val pcm16kMonoBytes: ByteArray,
    val wavBytes: ByteArray,
    val durationMs: Long,
    val startOffsetSeconds: Int,
    val rmsDecibels: Float,
    val isLikelyNoise: Boolean
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AudioSegment) return false
        return segmentIndex == other.segmentIndex &&
            durationMs == other.durationMs &&
            startOffsetSeconds == other.startOffsetSeconds &&
            rmsDecibels == other.rmsDecibels &&
            isLikelyNoise == other.isLikelyNoise &&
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
    val mode: AnalysisMode = AnalysisMode.FIREBASE_AI_LOGIC,
    val sessionState: RecitationSessionState = RecitationSessionState.Idle,
    val surahNumber: Int = 1,
    val surahNameTr: String = "Fâtiha",
    val startAyah: Int = 1,
    val endAyah: Int = 7,
    val allAvailableAyahs: List<Ayah> = emptyList(),
    val selectedAyahs: List<Ayah> = emptyList(),
    val alignedWords: List<AlignedQuranWord> = emptyList(),
    val currentAyahIndex: Int = 0,
    val currentWordGlobalIndex: Int = -1,
    val elapsedSeconds: Int = 0,
    val telemetryLevels: List<Float> = List(28) { 0.06f },
    val decibels: Float = 0f,
    val processedSegmentCount: Int = 0,
    val findings: List<RecitationFinding> = emptyList(),
    val teacherStreamText: String = "",
    val isTeacherResponding: Boolean = false,
    val teacherMessages: List<TeacherChatMessage> = emptyList(),
    val isRepeatingPassage: Boolean = false,
    val repeatingAyahNumber: Int? = null,
    val connectionStatusTr: String = "Hazır • Altyapı Bağlı",
    val isLoadingAyahs: Boolean = false,
    val dataErrorTr: String? = null
) {
    val currentAyah: Ayah?
        get() = selectedAyahs.getOrNull(currentAyahIndex)

    val progressFraction: Float
        get() {
            if (alignedWords.isEmpty()) return 0f
            val completed = alignedWords.count {
                it.status == WordAlignmentStatus.RECOGNIZED ||
                    it.status == WordAlignmentStatus.NEEDS_ATTENTION ||
                    it.status == WordAlignmentStatus.UNCERTAIN
            }
            return (completed.toFloat() / alignedWords.size.toFloat()).coerceIn(0f, 1f)
        }
}
