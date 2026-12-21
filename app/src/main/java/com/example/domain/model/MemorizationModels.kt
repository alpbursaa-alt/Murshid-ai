package com.example.domain.model

enum class MemorizationStatus(val labelTr: String) {
    NEW("Yeni"),
    LEARNING("Çalışılıyor"),
    NEEDS_REVIEW("Tekrar Gerekli"),
    MEMORIZED("Ezberlendi")
}

enum class MemorizationMode(val titleTr: String, val descriptionTr: String) {
    HIDE_REVEAL("Gizle / Göster", "Ayeti gizleyerek hafızandan oku, sonra açıp kontrol et."),
    WORD_BY_WORD("Kelime Kelime", "Ayetin kelimelerini sırayla tek tek açarak ezberini pekiştir."),
    RANDOM_TEST("Rastgele Sınav", "Ezberlediğin veya seçtiğin suredeki ayetlerden rastgele kendini dene.")
}

enum class HifzLearningMode(val titleTr: String, val descriptionTr: String) {
    LISTENING("Dinleme", "Doğrulanmış referans tilaveti dinleyerek zihninde pekiştir."),
    READING("Okuma", "Uthmani Arapça metni dikkatle okuyarak aşinalık kazan."),
    REPETITION("Tekrar", "Her ayeti hedeflenen sayıda sakin biçimde tekrar et."),
    RECALL("Hatırlama", "Ayeti gizleyip kademeli ipuçlarıyla hafızandan getir.")
}

enum class RecallGrade(
    val labelTr: String,
    val shortLabelTr: String,
    val qualityScore: Int // 0..3 transparent quality rating
) {
    FORGOT("Unuttum", "Tekrar", 0),
    HARD("Zorlandım", "Zor", 1),
    GOOD("Hatırladım", "İyi", 2),
    EASY("Akıcı", "Kolay", 3)
}

enum class MistakeType(val labelTr: String, val isConfirmedTextual: Boolean) {
    NONE("Hata Yok", false),
    TEXTUAL_RECALL_ERROR("Metin Hatırlama Hatası", true),
    UNCERTAIN_PRONUNCIATION("Belirsiz Telaffuz Değerlendirmesi", false)
}

enum class HintStage(val level: Int, val labelTr: String) {
    HIDDEN(0, "Tamamen Gizli"),
    FIRST_WORD(1, "İlk Kelime İpucu"),
    HALF_VERSE(2, "Yarım Ayet İpucu"),
    FULL_TEXT(3, "Tam Metin Açık")
}

enum class HifzSubScreen(val titleTr: String) {
    DASHBOARD("Hıfz Koçu"),
    DAILY_REVISIONS("Günlük Tekrarlar"),
    NEW_SESSION("Yeni Oturum"),
    HIDDEN_TEST("Gizli Ayet Testi"),
    WORD_COMPLETION("Kelime Tamamlama"),
    RANDOM_AYAH_TEST("Rastgele & Geçiş Testi"),
    HISTORY("Ezber Geçmişi"),
    CALENDAR("Tekrar Takvimi")
}

data class MemorizationEntry(
    val surahNumber: Int,
    val ayahNumber: Int,
    val surahNameTurkish: String,
    val status: MemorizationStatus,
    val reviewCount: Int,
    val successfulReps: Int = 0,
    val failedAttempts: Int = 0,
    val easeFactor: Float = 2.5f,
    val confidence: Float = 0f, // 0.0..1.0
    val intervalDays: Int,
    val isWeak: Boolean = false,
    val lastMistakeType: MistakeType = MistakeType.NONE,
    val lastReviewedAtMillis: Long?,
    val nextReviewAtMillis: Long
) {
    val isDueForReview: Boolean
        get() = status != MemorizationStatus.NEW && nextReviewAtMillis <= System.currentTimeMillis()

    val totalAttempts: Int
        get() = successfulReps + failedAttempts

    val accuracyPercent: Int
        get() = if (totalAttempts == 0) 0 else ((successfulReps.toFloat() / totalAttempts) * 100f).toInt()
}

data class MemorizationPlan(
    val id: Long = 0,
    val titleTr: String,
    val surahNumber: Int,
    val surahNameTurkish: String,
    val startAyah: Int,
    val endAyah: Int,
    val dailyNewAyahs: Int = 2,
    val dailyRevisionTarget: Int = 5,
    val preferredMode: HifzLearningMode = HifzLearningMode.RECALL,
    val isActive: Boolean = true,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val isSampleData: Boolean = false
)

data class MemorizationHistoryRecord(
    val id: Long = 0,
    val surahNumber: Int,
    val surahNameTurkish: String,
    val startAyah: Int,
    val endAyah: Int,
    val sessionTypeLabelTr: String,
    val learningMode: HifzLearningMode,
    val totalItems: Int,
    val correctCount: Int,
    val textualMistakeCount: Int,
    val uncertainPronunciationCount: Int,
    val accuracyPercent: Int,
    val durationSeconds: Int,
    val notesTr: String? = null,
    val timestampMillis: Long = System.currentTimeMillis(),
    val isSampleData: Boolean = false
)

data class WordBlankQuestion(
    val ayah: Ayah,
    val words: List<String>,
    val blankIndex: Int,
    val correctWord: String,
    val options: List<String>,
    val selectedOption: String? = null,
    val isCorrect: Boolean? = null
)

data class RandomTestQuestion(
    val promptAyah: Ayah,
    val targetNextAyah: Ayah?,
    val isTransitionMode: Boolean,
    val promptTextArabic: String,
    val expectedAnswerArabic: String
)

data class RevisionCalendarDay(
    val epochDay: Long,
    val dayOfMonth: Int,
    val dayLabelTr: String,
    val scheduledCount: Int,
    val completedCount: Int,
    val weakDueCount: Int,
    val isToday: Boolean
)
