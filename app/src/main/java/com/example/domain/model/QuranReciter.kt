package com.example.domain.model

import java.util.Locale

data class QuranReciter(
    val id: String,
    val nameTr: String,
    val nameArabic: String,
    val styleTr: String,
    val bitrateKbps: Int,
    val everyAyahFolder: String,
    val descriptionTr: String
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
        QuranReciter(
            id = "ar.alafasy",
            nameTr = "Mişârî Râşid el-Afâsî",
            nameArabic = "مشاري راشد العفاسي",
            styleTr = "Mürattel",
            bitrateKbps = 128,
            everyAyahFolder = "Alafasy_128kbps",
            descriptionTr = "Berrak ve akıcı okuyuşuyla dünya çapında en çok dinlenen kârilerdendir."
        ),
        QuranReciter(
            id = "ar.husary",
            nameTr = "Mahmûd Halîl el-Husarî",
            nameArabic = "محمود خليل الحصري",
            styleTr = "Mürattel • Eğitim",
            bitrateKbps = 128,
            everyAyahFolder = "Husary_128kbps",
            descriptionTr = "Harf çıkışları ve tecvid kuralları son derece net; ezber ve eğitim için ideal."
        ),
        QuranReciter(
            id = "ar.abdulbasitmurattal",
            nameTr = "Abdülbâsit Abdüssamed",
            nameArabic = "عبد الباسط عبد الصمد",
            styleTr = "Mürattel",
            bitrateKbps = 192,
            everyAyahFolder = "Abdul_Basit_Murattal_192kbps",
            descriptionTr = "Klasik Mısır tilavet ekolünün yüksek kaliteli mürattel okuyuşu."
        ),
        QuranReciter(
            id = "ar.abdulbasitmujawwad",
            nameTr = "Abdülbâsit Abdüssamed",
            nameArabic = "عبد الباسط عبد الصمد",
            styleTr = "Mücevved",
            bitrateKbps = 128,
            everyAyahFolder = "Abdul_Basit_Mujawwad_128kbps",
            descriptionTr = "Makamlı ve yavaş tempolu mücevved tilavet."
        ),
        QuranReciter(
            id = "ar.minshawi",
            nameTr = "Muhammed Sıddîk el-Minşâvî",
            nameArabic = "محمد صديق المنشاوي",
            styleTr = "Mürattel",
            bitrateKbps = 128,
            everyAyahFolder = "Minshawy_Murattal_128kbps",
            descriptionTr = "Huşû dolu ve duygu yüklü klasik mürattel okuyuş."
        ),
        QuranReciter(
            id = "ar.abdurrahmaansudais",
            nameTr = "Abdurrahmân es-Südeys",
            nameArabic = "عبد الرحمن السديس",
            styleTr = "Mürattel",
            bitrateKbps = 192,
            everyAyahFolder = "Abdurrahmaan_As-Sudais_192kbps",
            descriptionTr = "Mescid-i Harâm'ın tanınmış imamlarından güçlü ve net tilavet."
        ),
        QuranReciter(
            id = "ar.mahermuaiqly",
            nameTr = "Mâhir el-Muaykılî",
            nameArabic = "ماهر المعيقلي",
            styleTr = "Mürattel",
            bitrateKbps = 128,
            everyAyahFolder = "MaherAlMuaiqly128kbps",
            descriptionTr = "Dinlendirici tonu ve dengeli temposuyla günlük tilavet için çok tercih edilir."
        ),
        QuranReciter(
            id = "ar.shaatree",
            nameTr = "Ebû Bekir eş-Şâtırî",
            nameArabic = "أبو بكر الشاطري",
            styleTr = "Mürattel",
            bitrateKbps = 128,
            everyAyahFolder = "Abu_Bakr_Ash-Shaatree_128kbps",
            descriptionTr = "Sakin ve anlaşılır vakıf-ibtida uyumlu mürattel okuyuş."
        ),
        QuranReciter(
            id = "ar.ghamadi",
            nameTr = "Sa'd el-Gâmidî",
            nameArabic = "سعد الغامدي",
            styleTr = "Mürattel • Düşük Veri",
            bitrateKbps = 40,
            everyAyahFolder = "Ghamadi_40kbps",
            descriptionTr = "Yavaş internet bağlantılarında hızlı açılan düşük boyutlu ses akışı."
        )
    )

    fun byId(id: String?): QuranReciter {
        if (id.isNullOrBlank()) return all.first()
        return all.firstOrNull { it.id == id } ?: all.first()
    }
}
