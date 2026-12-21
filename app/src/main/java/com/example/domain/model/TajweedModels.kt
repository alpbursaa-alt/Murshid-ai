package com.example.domain.model

enum class TajweedLevel(val titleTr: String, val order: Int) {
    BEGINNER("Başlangıç", 1),
    INTERMEDIATE("Orta", 2),
    ADVANCED("İleri", 3)
}

enum class TajweedCategory(val titleTr: String) {
    ALL("Tümü"),
    ARTICULATION("Mahreç ve Sıfatlar"),
    NOON_TANWEEN("Nûn & Mîm Kuralları"),
    MADD_STOP("Med, Kalkale ve Vakıf")
}

enum class MakhrajZone(
    val titleTr: String,
    val titleArabic: String,
    val shortExplanationTr: String,
    val classicalSourceTr: String
) {
    AL_JAWF(
        titleTr = "Cevf (Ağız-Boğaz Boşluğu)",
        titleArabic = "الْجَوْفُ",
        shortExplanationTr = "Üç med harfinin (ا و ي) kesintisiz uzatılarak çıktığı boşluktur.",
        classicalSourceTr = "el-Mukaddimetü'l-Cezeriyye"
    ),
    AL_HALQ(
        titleTr = "Halk (Boğaz)",
        titleArabic = "الْحَلْقُ",
        shortExplanationTr = "Boğazın alt, orta ve üst kısımlarından altı harf (ء هـ ع ح غ خ) çıkar.",
        classicalSourceTr = "el-Mukaddimetü'l-Cezeriyye"
    ),
    AL_LISAN(
        titleTr = "Lisân (Dil)",
        titleArabic = "اللِّسَانُ",
        shortExplanationTr = "Dil kökü, ortası, yanları ve ucunun damak ve dişlerle temasıyla 18 harf çıkar.",
        classicalSourceTr = "el-Mukaddimetü'l-Cezeriyye"
    ),
    ASH_SHAFATAN(
        titleTr = "Şefeteyn (Dudaklar)",
        titleArabic = "الشَّفَتَانِ",
        shortExplanationTr = "Alt dudak-üst diş teması ve iki dudak hareketleriyle 4 harf (ف ب م و) çıkar.",
        classicalSourceTr = "el-Mukaddimetü'l-Cezeriyye"
    ),
    AL_KHAYSHUM(
        titleTr = "Hayşûm (Geniz)",
        titleArabic = "الْخَيْشُومُ",
        shortExplanationTr = "Mîm ve Nûn harflerine eşlik eden gunne tınısının çıktığı geniz boşluğudur.",
        classicalSourceTr = "el-Mukaddimetü'l-Cezeriyye"
    )
}

data class ArabicLetterInfo(
    val glyph: String,
    val nameTr: String,
    val nameArabic: String,
    val makhrajZone: MakhrajZone,
    val articulationDetailTr: String,
    val sifatSummaryTr: String,
    val sampleWordArabic: String,
    val isHeavy: Boolean = false
)

data class TajweedExampleTerm(
    val arabicLetters: String,
    val titleTr: String,
    val descriptionTr: String,
    val verifiedAyahRefTr: String? = null,
    val referenceAudioUrl: String? = null,
    val audioReciterTr: String? = null
)

data class TajweedQuizQuestion(
    val id: String,
    val questionTr: String,
    val arabicPrompt: String? = null,
    val optionsTr: List<String>,
    val correctOptionIndex: Int,
    val explanationTr: String
)

data class TajweedTopic(
    val id: String,
    val titleTr: String,
    val subtitleArabic: String,
    val category: TajweedCategory,
    val level: TajweedLevel = TajweedLevel.BEGINNER,
    val shortDescriptionTr: String,
    val detailedExplanationTr: String,
    val articulationPointTr: String = "",
    val sourceReferenceTr: String = "Klasik Kıraat ve Tecvid Kaynakları",
    val reviewStatusTr: String = "Klasik Kaynağa Dayalı • İncelenebilir",
    val keyLettersOrRules: List<TajweedExampleTerm>,
    val commonMistakesTr: List<String>,
    val practiceStepsTr: List<String>,
    val referenceAudioUrl: String? = null,
    val referenceAudioLabelTr: String? = null,
    val quizQuestions: List<TajweedQuizQuestion> = emptyList(),
    val isCompleted: Boolean = false,
    val lastStudiedAtMillis: Long? = null,
    val quizBestScore: Int = 0,
    val quizTotalQuestions: Int = 0,
    val repetitionsCompleted: Int = 0,
    val orderIndex: Int
)
