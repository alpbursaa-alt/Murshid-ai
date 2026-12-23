package com.example.data.engine

import kotlin.math.max
import kotlin.math.min

/**
 * Pure, deterministic Arabic Quran text normalization and similarity utilities
 * for real-time on-device recitation tracking (Tarteel-style word alignment).
 */
object ArabicQuranNormalizer {

    // Arabic tashkeel / harakat, Quranic annotation marks, superscript alef, tatweel, ZWJ/ZWNJ
    private val DIACRITICS_AND_MARKS = Regex(
        "[\\u0610-\\u061A\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640\\u200C-\\u200F\\uFEFF\\u06DD\\u06DE\\u06E9]"
    )

    private val NON_ARABIC_EDGE = Regex("[^\\u0621-\\u064A\\s]+")
    private val WHITESPACE = Regex("\\s+")

    /**
     * Converts Uthmani Quran Arabic or raw ASR Arabic transcript into canonical skeleton letters
     * for fair, diacritic-tolerant word matching.
     */
    fun normalize(input: String): String {
        if (input.isBlank()) return ""
        val stripped = DIACRITICS_AND_MARKS.replace(input, "")
        val sb = StringBuilder(stripped.length)
        for (ch in stripped) {
            when (ch) {
                'أ', 'إ', 'آ', 'ٱ', 'ٲ', 'ٳ' -> sb.append('ا')
                'ى', 'ی' -> sb.append('ي')
                'ؤ' -> sb.append('و')
                'ئ' -> sb.append('ي')
                'ة' -> sb.append('ه')
                'ک' -> sb.append('ك')
                else -> sb.append(ch)
            }
        }
        return NON_ARABIC_EDGE.replace(sb.toString(), " ")
            .replace(WHITESPACE, " ")
            .trim()
    }

    /**
     * Splits a spoken Arabic transcript into individual normalized tokens.
     */
    fun tokenizeSpoken(transcript: String): List<String> {
        val cleaned = transcript.trim()
        if (cleaned.isEmpty()) return emptyList()
        return cleaned.split(WHITESPACE)
            .mapNotNull { raw ->
                val norm = normalize(raw)
                if (norm.isNotEmpty()) raw else null
            }
    }

    // Exact verified Uthmani defective-alef/waw orthography variants (never blind alef-stripping!)
    private val UTHMANI_ORTHO_EQUIVALENTS: Map<String, Set<String>> = mapOf(
        "الرحمن" to setOf("الرحمان"),
        "الرحمان" to setOf("الرحمن"),
        "ملك" to setOf("مالك"),
        "مالك" to setOf("ملك"),
        "العلمين" to setOf("العالمين"),
        "العالمين" to setOf("العلمين"),
        "السموت" to setOf("السماوات", "السموات"),
        "الصلوه" to setOf("الصلاه"),
        "الزكوه" to setOf("الزكاه"),
        "الحيوه" to setOf("الحياه"),
        "الغدوه" to setOf("الغداه"),
        "النجوه" to setOf("النجاه"),
        "مشكوه" to setOf("مشكاه"),
        "الربوا" to setOf("الربا"),
        "اله" to setOf("الاه"),
        "ذلك" to setOf("ذالك"),
        "هذا" to setOf("هاذا"),
        "لكن" to setOf("لاكن"),
        "اوليك" to setOf("اولايك"),
        "هولا" to setOf("هاولا"),
        "طه" to setOf("طاه"),
        "يس" to setOf("ياسين")
    )

    /**
     * Normalized Levenshtein similarity in [0.0, 1.0].
     * Handles genuine Uthmani dagger-alef (\u0670) expansions (e.g., "ٱلرَّحْمَٰنِ" vs "الرحمان",
     * "مَٰلِكِ" vs "مالك") without blindly stripping alef from distinct words like "قال" vs "قل".
     */
    fun similarity(expectedRaw: String, spokenRaw: String): Float {
        val a = normalize(expectedRaw)
        val b = normalize(spokenRaw)
        if (a.isEmpty() && b.isEmpty()) return 1f
        if (a.isEmpty() || b.isEmpty()) return 0f
        if (a == b) return 1f

        // Check genuine Uthmani dagger-alef expansion on expected word (and on spoken if emitted)
        val expExpanded = if (expectedRaw.contains('\u0670')) {
            normalize(expectedRaw.replace("\u0670", "ا"))
        } else null
        if (expExpanded != null && expExpanded == b) {
            return 1f
        }
        val spkExpanded = if (spokenRaw.contains('\u0670')) {
            normalize(spokenRaw.replace("\u0670", "ا"))
        } else null
        if (spkExpanded != null && (spkExpanded == a || spkExpanded == expExpanded)) {
            return 1f
        }

        // Check exact verified Uthmani spelling equivalents
        if (UTHMANI_ORTHO_EQUIVALENTS[a]?.contains(b) == true ||
            UTHMANI_ORTHO_EQUIVALENTS[b]?.contains(a) == true
        ) {
            return 1f
        }

        // Return strict normalized Levenshtein against the closer of normalized vs dagger-alef-expanded form
        val baseSim = normalizedLevenshtein(a, b)
        return if (expExpanded != null && expExpanded.isNotEmpty() && expExpanded != a) {
            max(baseSim, normalizedLevenshtein(expExpanded, b))
        } else {
            baseSim
        }
    }

    private fun normalizedLevenshtein(a: String, b: String): Float {
        val maxLen = max(a.length, b.length)
        if (maxLen == 0) return 1f
        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(
                    min(curr[j - 1] + 1, prev[j] + 1),
                    prev[j - 1] + cost
                )
            }
            System.arraycopy(curr, 0, prev, 0, prev.size)
        }
        val dist = prev[b.length]
        return (1f - dist.toFloat() / maxLen.toFloat()).coerceIn(0f, 1f)
    }

    /**
     * Checks whether two consonant-matching Arabic words have a meaningful core harakat mismatch
     * (fatha/kasra/damma/shaddah) when the recognizer actually emitted diacritics.
     * Ignores final-letter waqf/tanween endings so natural pausing never causes false alarms.
     */
    fun hasSignificantHarakatDifference(expectedUthmani: String, spokenVocalized: String): String? {
        val coreHarakat = setOf('\u064E', '\u064F', '\u0650', '\u0651', '\u0652') // fatha, damma, kasra, shaddah, sukun
        val spokenHasDiacritics = spokenVocalized.any { it in coreHarakat }
        if (!spokenHasDiacritics) return null

        val expPairs = extractLetterHarakatPairs(expectedUthmani)
        val spkPairs = extractLetterHarakatPairs(spokenVocalized)
        if (expPairs.isEmpty() || spkPairs.isEmpty()) return null

        // Compare interior letters (exclude final letter to respect waqf/sukun pausing)
        val limit = min(expPairs.size, spkPairs.size) - 1
        for (i in 0 until max(0, limit)) {
            val (ec, eh) = expPairs[i]
            val (sc, sh) = spkPairs[i]
            if (normalize(ec.toString()) != normalize(sc.toString())) continue
            if (eh == null || sh == null) continue
            if (eh != sh) {
                val expLabel = harakatNameTr(eh)
                val spkLabel = harakatNameTr(sh)
                if (expLabel != null && spkLabel != null) {
                    return "'$ec' harfinde $expLabel beklenirken $spkLabel algılandı."
                }
            }
        }
        return null
    }

    private fun extractLetterHarakatPairs(word: String): List<Pair<Char, Char?>> {
        val coreHarakat = setOf('\u064E', '\u064F', '\u0650', '\u0651', '\u0652')
        val pairs = mutableListOf<Pair<Char, Char?>>()
        var i = 0
        while (i < word.length) {
            val c = word[i]
            if (c in '\u0621'..'\u064A' || c == 'ٱ') {
                var primaryHarakah: Char? = null
                var j = i + 1
                while (j < word.length && word[j] !in '\u0621'..'\u064A' && word[j] != 'ٱ') {
                    val mark = word[j]
                    if (mark in coreHarakat && primaryHarakah == null) {
                        primaryHarakah = mark
                    } else if (mark == '\u0651') {
                        primaryHarakah = '\u0651' // prioritize shaddah
                    }
                    j++
                }
                pairs.add(c to primaryHarakah)
                i = j
            } else {
                i++
            }
        }
        return pairs
    }

    private fun harakatNameTr(mark: Char): String? = when (mark) {
        '\u064E' -> "üstün (fetha)"
        '\u0650' -> "esre (kesra)"
        '\u064F' -> "ötre (damme)"
        '\u0651' -> "şedde"
        '\u0652' -> "cezim (sükûn)"
        else -> null
    }

    /**
     * Extracts honest, rule-based Tajweed reminders from verified Arabic spelling patterns.
     * Never claims acoustic measurement; purely reminds learner what to watch for in that word.
     */
    fun detectTajweedReminderTr(uthmaniWord: String): Pair<String, String>? {
        val qalqalahChars = setOf('ق', 'ط', 'ب', 'ج', 'د')
        for (i in 0 until uthmaniWord.length - 1) {
            val c = uthmaniWord[i]
            val next = uthmaniWord[i + 1]
            // Sakin qalqalah letter
            if (c in qalqalahChars && next == '\u0652') {
                return "Kalkale Hatırlatması" to
                    "Bu kelimede cezimli '$c' harfi var; harfi hafifçe yankılayarak (kalkale) okuyun."
            }
            // Shaddah on nun or meem => ghunnah reminder
            if ((c == 'ن' || c == 'م') && next == '\u0651') {
                return "Gunne Hatırlatması" to
                    "Şeddeli '${c}' harfinde genizden yaklaşık 2 hareke (gunne) tutmaya dikkat edin."
            }
        }
        if (uthmaniWord.contains('\u0653')) { // Arabic maddah above
            return "Med İşareti Hatırlatması" to
                "Bu kelimede med işareti (ـٓ) var; uzatmayı yeterli süre korumaya özen gösterin."
        }
        if (uthmaniWord.contains('\u0670')) { // superscript dagger alef
            return "Med-i Tabîî (Çeker)" to
                "Bu kelimedeki dik üstün (çeker) işaretini yaklaşık 2 hareke (1 elif miktarı) uzatarak okuyun."
        }
        return null
    }
}
