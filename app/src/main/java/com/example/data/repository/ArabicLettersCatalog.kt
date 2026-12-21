package com.example.data.repository

import com.example.domain.model.ArabicLetterInfo
import com.example.domain.model.MakhrajZone

/**
 * Interactive 28-letter classical Arabic phonetic catalog mapped to the 5 major Makharij zones
 * according to al-Muqaddimah al-Jazariyyah.
 * Clearly labeled as reviewable educational reference data.
 */
object ArabicLettersCatalog {
    val allLetters: List<ArabicLetterInfo> = listOf(
        // Halk (Throat) - 6
        ArabicLetterInfo("ء", "Hemze", "هَمْزَة", MakhrajZone.AL_HALQ, "Boğazın en alt kısmı (aksa'l-halk).", "Cehr • Şiddet • İstifâl", "أَمْ"),
        ArabicLetterInfo("هـ", "Hâ (Güzel He)", "هَاء", MakhrajZone.AL_HALQ, "Boğazın en alt kısmı (aksa'l-halk).", "Hems • Rihvet • İstifâl", "هُوَ"),
        ArabicLetterInfo("ع", "Ayn", "عَيْن", MakhrajZone.AL_HALQ, "Boğazın orta kısmı (vasatu'l-halk).", "Cehr • Beyniyye • İstifâl", "عَلِيمٌ"),
        ArabicLetterInfo("ح", "Hâ (Keskin Ha)", "حَاء", MakhrajZone.AL_HALQ, "Boğazın orta kısmı (vasatu'l-halk).", "Hems • Rihvet • İstifâl", "حَمْدٌ"),
        ArabicLetterInfo("غ", "Gayn", "غَيْن", MakhrajZone.AL_HALQ, "Boğazın ağıza yakın üst kısmı (edna'l-halk).", "Cehr • Rihvet • İsti'lâ", "غَيْرِ", isHeavy = true),
        ArabicLetterInfo("خ", "Hı", "خَاء", MakhrajZone.AL_HALQ, "Boğazın ağıza yakın üst kısmı (edna'l-halk).", "Hems • Rihvet • İsti'lâ", "خَلَقَ", isHeavy = true),

        // Lisan (Tongue) - 18
        ArabicLetterInfo("ق", "Kaf", "قَاف", MakhrajZone.AL_LISAN, "Dil kökü ile üst yumuşak damak.", "Cehr • Şiddet • İsti'lâ • Kalkale", "قُلْ", isHeavy = true),
        ArabicLetterInfo("ك", "Kef", "كَاف", MakhrajZone.AL_LISAN, "Dil kökünün hemen önü ile üst damak.", "Hems • Şiddet • İstifâl", "كَرِيمٌ"),
        ArabicLetterInfo("ج", "Cîm", "جِيم", MakhrajZone.AL_LISAN, "Dil ortası ile üst damak ortası.", "Cehr • Şiddet • Kalkale", "جَنَّةٌ"),
        ArabicLetterInfo("ش", "Şîn", "شِين", MakhrajZone.AL_LISAN, "Dil ortası ile üst damak ortası (nefes yayılarak).", "Hems • Rihvet • Tefeşşî", "شَمْسٌ"),
        ArabicLetterInfo("ي", "Yâ", "يَاء", MakhrajZone.AL_LISAN, "Dil ortası ile üst damak (med hâlinde Cevf).", "Cehr • Rihvet • İstifâl", "يَوْمِ"),
        ArabicLetterInfo("ض", "Dâd", "ضَاد", MakhrajZone.AL_LISAN, "Dilin yan kenarı ile üst azı dişleri.", "Cehr • Rihvet • İsti'lâ • Itbâk • İstitâle", "ضَالِّينَ", isHeavy = true),
        ArabicLetterInfo("ل", "Lâm", "لَام", MakhrajZone.AL_LISAN, "Dilin ön yanları ile üst diş etleri.", "Cehr • Beyniyye • İnhirâf", "لِلَّهِ"),
        ArabicLetterInfo("ن", "Nûn", "نُون", MakhrajZone.AL_LISAN, "Dil ucu ile üst ön diş etleri (geniz eşlikli).", "Cehr • Beyniyye • Ğunne", "نَعْبُدُ"),
        ArabicLetterInfo("ر", "Râ", "رَاء", MakhrajZone.AL_LISAN, "Dil ucu üst yüzü ile üst ön diş etleri.", "Cehr • Beyniyye • Tekrîr", "رَبِّ"),
        ArabicLetterInfo("ط", "Tı", "طَاء", MakhrajZone.AL_LISAN, "Dil ucu ile üst ön diş kökleri.", "Cehr • Şiddet • İsti'lâ • Itbâk • Kalkale", "طَيِّبًا", isHeavy = true),
        ArabicLetterInfo("د", "Dâl", "دَال", MakhrajZone.AL_LISAN, "Dil ucu ile üst ön diş kökleri.", "Cehr • Şiddet • Kalkale", "دِينِ"),
        ArabicLetterInfo("ت", "Tâ", "تَاء", MakhrajZone.AL_LISAN, "Dil ucu ile üst ön diş kökleri.", "Hems • Şiddet • İstifâl", "تَبَّتْ"),
        ArabicLetterInfo("ص", "Sâd", "صَاد", MakhrajZone.AL_LISAN, "Dil ucu ile alt ön dişlerin iç yüzü.", "Hems • Rihvet • İsti'lâ • Itbâk • Safîr", "صِرَاطَ", isHeavy = true),
        ArabicLetterInfo("ز", "Zây", "زَاي", MakhrajZone.AL_LISAN, "Dil ucu ile alt ön dişlerin iç yüzü.", "Cehr • Rihvet • Safîr", "زَكَاةً"),
        ArabicLetterInfo("س", "Sîn", "سِين", MakhrajZone.AL_LISAN, "Dil ucu ile alt ön dişlerin iç yüzü.", "Hems • Rihvet • Safîr", "سَمِيعٌ"),
        ArabicLetterInfo("ظ", "Zı", "ظَاء", MakhrajZone.AL_LISAN, "Dil ucu ile üst ön dişlerin ucu (peltek, kalın).", "Cehr • Rihvet • İsti'lâ • Itbâk", "ظَلَمُوا", isHeavy = true),
        ArabicLetterInfo("ذ", "Zel", "ذَال", MakhrajZone.AL_LISAN, "Dil ucu ile üst ön dişlerin ucu (peltek, ince).", "Cehr • Rihvet • İstifâl", "ذِكْرٌ"),
        ArabicLetterInfo("ث", "Peltek Se", "ثَاء", MakhrajZone.AL_LISAN, "Dil ucu ile üst ön dişlerin ucu (peltek, ince).", "Hems • Rihvet • İstifâl", "ثَوَابٌ"),

        // Shafatan (Lips) - 4
        ArabicLetterInfo("ف", "Fâ", "فَاء", MakhrajZone.ASH_SHAFATAN, "Üst ön diş uçları ile alt dudağın iç kısmı.", "Hems • Rihvet • İstifâl", "فَلَقِ"),
        ArabicLetterInfo("ب", "Bâ", "بَاء", MakhrajZone.ASH_SHAFATAN, "İki dudağın tam kapanıp açılması.", "Cehr • Şiddet • Kalkale", "بِسْمِ"),
        ArabicLetterInfo("م", "Mîm", "مِيم", MakhrajZone.ASH_SHAFATAN, "İki dudağın kapanışı (genizden gunne ile).", "Cehr • Beyniyye • Ğunne", "مَالِكِ"),
        ArabicLetterInfo("و", "Vâv", "وَاو", MakhrajZone.ASH_SHAFATAN, "İki dudağın öne yuvarlanması (med hâlinde Cevf).", "Cehr • Rihvet • İstifâl", "وَإِيَّاكَ")
    )

    fun lettersForZone(zone: MakhrajZone): List<ArabicLetterInfo> = when (zone) {
        MakhrajZone.AL_JAWF -> allLetters.filter { it.glyph == "ي" || it.glyph == "و" }
        MakhrajZone.AL_KHAYSHUM -> allLetters.filter { it.glyph == "ن" || it.glyph == "م" }
        else -> allLetters.filter { it.makhrajZone == zone }
    }
}
