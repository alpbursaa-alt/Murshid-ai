package com.example.domain.model

import java.util.Locale

enum class ReciterStyleCategory(val labelTr: String) {
    MURATTAL("Mürattel"),
    MUJAWWAD("Mücevved"),
    MUALLIM("Muallim")
}

data class QuranReciter(
    val id: String,
    val nameTr: String,
    val nameArabic: String,
    val styleTr: String,
    val bitrateKbps: Int,
    val everyAyahFolder: String,
    val descriptionTr: String,
    val styleCategory: ReciterStyleCategory = ReciterStyleCategory.MURATTAL
) {
    fun buildAyahAudioUrl(surahNumber: Int, ayahNumber: Int): String {
        val surahPadded = String.format(Locale.US, "%03d", surahNumber.coerceIn(1, 114))
        val ayahPadded = String.format(Locale.US, "%03d", ayahNumber.coerceAtLeast(1))
        return "https://everyayah.com/data/$everyAyahFolder/$surahPadded$ayahPadded.mp3"
    }
}

object QuranReciters {
    const val DEFAULT_RECITER_ID = "ar.alafasy"

    val all: List<QuranReciter> = listOf(
        // --- Existing 9 reciters (IDs preserved for saved DataStore preferences) ---
        QuranReciter(
            id = "ar.alafasy",
            nameTr = "Mişârî Râşid el-Afâsî",
            nameArabic = "مشاري راشد العفاسي",
            styleTr = "Mürattel",
            bitrateKbps = 128,
            everyAyahFolder = "Alafasy_128kbps",
            descriptionTr = "Berrak ve akıcı okuyuşuyla dünya çapında en çok dinlenen kârilerdendir.",
            styleCategory = ReciterStyleCategory.MURATTAL
        ),
        QuranReciter(
            id = "ar.husary",
            nameTr = "Mahmûd Halîl el-Husarî",
            nameArabic = "محمود خليل الحصري",
            styleTr = "Mürattel • Eğitim",
            bitrateKbps = 128,
            everyAyahFolder = "Husary_128kbps",
            descriptionTr = "Harf çıkışları ve tecvid kuralları son derece net; ezber ve eğitim için ideal.",
            styleCategory = ReciterStyleCategory.MURATTAL
        ),
        QuranReciter(
            id = "ar.abdulbasitmurattal",
            nameTr = "Abdülbâsit Abdüssamed",
            nameArabic = "عبد الباسط عبد الصمد",
            styleTr = "Mürattel",
            bitrateKbps = 192,
            everyAyahFolder = "Abdul_Basit_Murattal_192kbps",
            descriptionTr = "Klasik Mısır tilavet ekolünün yüksek kaliteli mürattel okuyuşu.",
            styleCategory = ReciterStyleCategory.MURATTAL
        ),
        QuranReciter(
            id = "ar.abdulbasitmujawwad",
            nameTr = "Abdülbâsit Abdüssamed",
            nameArabic = "عبد الباسط عبد الصمد",
            styleTr = "Mücevved",
            bitrateKbps = 128,
            everyAyahFolder = "Abdul_Basit_Mujawwad_128kbps",
            descriptionTr = "Makamlı, nefes hâkimiyeti yüksek ve yavaş tempolu mücevved tilavet.",
            styleCategory = ReciterStyleCategory.MUJAWWAD
        ),
        QuranReciter(
            id = "ar.minshawi",
            nameTr = "Muhammed Sıddîk el-Minşâvî",
            nameArabic = "محمد صديق المنشاوي",
            styleTr = "Mürattel",
            bitrateKbps = 128,
            everyAyahFolder = "Minshawy_Murattal_128kbps",
            descriptionTr = "Huşû dolu ve duygu yüklü klasik mürattel okuyuş.",
            styleCategory = ReciterStyleCategory.MURATTAL
        ),
        QuranReciter(
            id = "ar.abdurrahmaansudais",
            nameTr = "Abdurrahmân es-Südeys",
            nameArabic = "عبد الرحمن السديس",
            styleTr = "Mürattel",
            bitrateKbps = 192,
            everyAyahFolder = "Abdurrahmaan_As-Sudais_192kbps",
            descriptionTr = "Mescid-i Harâm'ın tanınmış imamlarından güçlü ve net tilavet.",
            styleCategory = ReciterStyleCategory.MURATTAL
        ),
        QuranReciter(
            id = "ar.mahermuaiqly",
            nameTr = "Mâhir el-Muaykılî",
            nameArabic = "ماهر المعيقلي",
            styleTr = "Mürattel",
            bitrateKbps = 128,
            everyAyahFolder = "MaherAlMuaiqly128kbps",
            descriptionTr = "Dinlendirici tonu ve dengeli temposuyla günlük tilavet için çok tercih edilir.",
            styleCategory = ReciterStyleCategory.MURATTAL
        ),
        QuranReciter(
            id = "ar.shaatree",
            nameTr = "Ebû Bekir eş-Şâtırî",
            nameArabic = "أبو بكر الشاطري",
            styleTr = "Mürattel",
            bitrateKbps = 128,
            everyAyahFolder = "Abu_Bakr_Ash-Shaatree_128kbps",
            descriptionTr = "Sakin ve anlaşılır vakıf-ibtida uyumlu mürattel okuyuş.",
            styleCategory = ReciterStyleCategory.MURATTAL
        ),
        QuranReciter(
            id = "ar.ghamadi",
            nameTr = "Sa'd el-Gâmidî",
            nameArabic = "سعد الغامدي",
            styleTr = "Mürattel • Düşük Veri",
            bitrateKbps = 40,
            everyAyahFolder = "Ghamadi_40kbps",
            descriptionTr = "Yavaş internet bağlantılarında hızlı açılan düşük boyutlu ses akışı.",
            styleCategory = ReciterStyleCategory.MURATTAL
        ),

        // --- New Mujawwad (Mücevved) recitations ---
        QuranReciter(
            id = "ar.husarymujawwad",
            nameTr = "Mahmûd Halîl el-Husarî",
            nameArabic = "محمود خليل الحصري",
            styleTr = "Mücevved",
            bitrateKbps = 128,
            everyAyahFolder = "Husary_128kbps_Mujawwad",
            descriptionTr = "Tecvid hassasiyetiyle makamlı icra edilen klasik mücevved hatim.",
            styleCategory = ReciterStyleCategory.MUJAWWAD
        ),
        QuranReciter(
            id = "ar.minshawimujawwad",
            nameTr = "Muhammed Sıddîk el-Minşâvî",
            nameArabic = "محمد صديق المنشاوي",
            styleTr = "Mücevved",
            bitrateKbps = 192,
            everyAyahFolder = "Minshawy_Mujawwad_192kbps",
            descriptionTr = "Ağlatan tilavet olarak bilinen derin, makamlı ve yüksek kaliteli mücevved okuyuş.",
            styleCategory = ReciterStyleCategory.MUJAWWAD
        ),
        QuranReciter(
            id = "ar.mustafaismail",
            nameTr = "Mustafa İsmâil",
            nameArabic = "مصطفى إسماعيل",
            styleTr = "Mücevved",
            bitrateKbps = 48,
            everyAyahFolder = "Mustafa_Ismail_48kbps",
            descriptionTr = "Mısır kıraat ekolünün efsanevi makam geçişleriyle tanınan mücevved tilaveti.",
            styleCategory = ReciterStyleCategory.MUJAWWAD
        ),

        // --- New Muallim (Teacher / Tajweed study) recitations ---
        QuranReciter(
            id = "ar.husarymuallim",
            nameTr = "Mahmûd Halîl el-Husarî",
            nameArabic = "محمود خليل الحصري",
            styleTr = "Muallim • Tekrar",
            bitrateKbps = 128,
            everyAyahFolder = "Husary_Muallim_128kbps",
            descriptionTr = "Her ayetin ardından tekrar boşluğu bırakan, ezber ve çocuklar için muallim okuyuş.",
            styleCategory = ReciterStyleCategory.MUALLIM
        ),
        QuranReciter(
            id = "ar.aymansowaid",
            nameTr = "Eymen Rüşdî Süveyd",
            nameArabic = "أيمن رشدي سويد",
            styleTr = "Muallim • Tecvid",
            bitrateKbps = 64,
            everyAyahFolder = "Ayman_Sowaid_64kbps",
            descriptionTr = "Günümüzün önde gelen tecvid âliminden örnek mahreç ve sıfat vurgulu okuyuş.",
            styleCategory = ReciterStyleCategory.MUALLIM
        ),

        // --- New Murattal reciters ---
        QuranReciter(
            id = "ar.yasserdussary",
            nameTr = "Yâsir ed-Devserî",
            nameArabic = "ياسر الدوسري",
            styleTr = "Mürattel",
            bitrateKbps = 128,
            everyAyahFolder = "Yasser_Ad-Dussary_128kbps",
            descriptionTr = "Mescid-i Harâm imamlarından etkileyici ve güçlü nefesli mürattel okuyuş.",
            styleCategory = ReciterStyleCategory.MURATTAL
        ),
        QuranReciter(
            id = "ar.nasseralqatami",
            nameTr = "Nâsır el-Katâmî",
            nameArabic = "ناصر القطامي",
            styleTr = "Mürattel",
            bitrateKbps = 128,
            everyAyahFolder = "Nasser_Alqatami_128kbps",
            descriptionTr = "Akıcı, duygulu ve modern Hicaz üsluplu mürattel tilavet.",
            styleCategory = ReciterStyleCategory.MURATTAL
        ),
        QuranReciter(
            id = "ar.saoodshuraym",
            nameTr = "Suûd eş-Şüreym",
            nameArabic = "سعود الشريم",
            styleTr = "Mürattel",
            bitrateKbps = 128,
            everyAyahFolder = "Saood_ash-Shuraym_128kbps",
            descriptionTr = "Hızlı, seri ve net ritimli Mescid-i Harâm tilavet üslubu.",
            styleCategory = ReciterStyleCategory.MURATTAL
        ),
        QuranReciter(
            id = "ar.muhammadjibreel",
            nameTr = "Muhammed Cibrîl",
            nameArabic = "محمد جبريل",
            styleTr = "Mürattel",
            bitrateKbps = 128,
            everyAyahFolder = "Muhammad_Jibreel_128kbps",
            descriptionTr = "Mısır ekolünden sıcak tonlu, dengeli ve huşû veren mürattel okuyuş.",
            styleCategory = ReciterStyleCategory.MURATTAL
        ),
        QuranReciter(
            id = "ar.muhammadayyoub",
            nameTr = "Muhammed Eyyûb",
            nameArabic = "محمد أيوب",
            styleTr = "Mürattel",
            bitrateKbps = 128,
            everyAyahFolder = "Muhammad_Ayyoub_128kbps",
            descriptionTr = "Mescid-i Nebevî'nin unutulmaz imamından vakur ve sade Hicaz tilaveti.",
            styleCategory = ReciterStyleCategory.MURATTAL
        ),
        QuranReciter(
            id = "ar.hanirifai",
            nameTr = "Hânî er-Rifâî",
            nameArabic = "هاني الرفاعي",
            styleTr = "Mürattel",
            bitrateKbps = 192,
            everyAyahFolder = "Hani_Rifai_192kbps",
            descriptionTr = "Yumuşak ses rengi ve yüksek ses kalitesiyle (192 kbps) içten tilavet.",
            styleCategory = ReciterStyleCategory.MURATTAL
        ),
        QuranReciter(
            id = "ar.faresabbad",
            nameTr = "Fâris Abbâd",
            nameArabic = "فارس عباد",
            styleTr = "Mürattel",
            bitrateKbps = 64,
            everyAyahFolder = "Fares_Abbad_64kbps",
            descriptionTr = "Duru, yumuşak ve dinleyeni yormayan akıcı Yemenli kâri okuyuşu.",
            styleCategory = ReciterStyleCategory.MURATTAL
        ),
        QuranReciter(
            id = "ar.alijaber",
            nameTr = "Ali Câbir",
            nameArabic = "علي جابر",
            styleTr = "Mürattel",
            bitrateKbps = 64,
            everyAyahFolder = "Ali_Jaber_64kbps",
            descriptionTr = "Mescid-i Harâm'ın klasik imamlarından sade ve vakarlı tilavet.",
            styleCategory = ReciterStyleCategory.MURATTAL
        ),
        QuranReciter(
            id = "ar.khalefatunaiji",
            nameTr = "Halîfe et-Tuneycî",
            nameArabic = "خليفة الطنيجي",
            styleTr = "Mürattel",
            bitrateKbps = 64,
            everyAyahFolder = "khalefa_al_tunaiji_64kbps",
            descriptionTr = "Tane tane, anlaşılır ve ezber takibine uygun düzenli tilavet.",
            styleCategory = ReciterStyleCategory.MURATTAL
        )
    )

    fun byId(id: String?): QuranReciter {
        if (id.isNullOrBlank()) return all.first()
        return all.firstOrNull { it.id == id } ?: all.first()
    }

    fun byCategory(category: ReciterStyleCategory?): List<QuranReciter> {
        if (category == null) return all
        return all.filter { it.styleCategory == category }
    }
}
