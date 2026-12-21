package com.example.data.importer

import com.example.data.local.entity.QuranWordEntity

/**
 * Validates verbatim Arabic Quranic text integrity and computes exact word-level
 * character ranges without altering, normalizing, or rewriting original Unicode characters.
 */
object QuranTextIndexer {

    private val arabicLetterRange = '\u0621'..'\u064A'
    private val arabicExtendedLetter = '\u0671' // Alef Wasla (ٱ)

    fun isValidArabicQuranText(text: String): Boolean {
        if (text.isBlank()) return false
        val hasArabicLetters = text.any { it in arabicLetterRange || it == arabicExtendedLetter }
        val hasLatinLetters = text.any { it in 'a'..'z' || it in 'A'..'Z' }
        return hasArabicLetters && !hasLatinLetters
    }

    /**
     * Checks whether the text contains Quranic vocalization/diacritics (tashkeel).
     */
    fun containsDiacritics(text: String): Boolean {
        return text.any { ch ->
            val code = ch.code
            code in 0x064B..0x065F || code == 0x0670 || code in 0x06D6..0x06DC
        }
    }

    /**
     * Computes 1-based word entities with exact UTF-16 character offsets inside [textArabicUthmani].
     * Guarantees: textArabicUthmani.substring(charStartInAyah, charEndInAyah) == word.textArabicUthmani.
     */
    fun indexWords(
        surahNumber: Int,
        ayahNumber: Int,
        textArabicUthmani: String,
        startingGlobalWordIndex: Int
    ): List<QuranWordEntity> {
        val result = mutableListOf<QuranWordEntity>()
        var idx = 0
        var wordIdx = 1
        var globalIdx = startingGlobalWordIndex
        val length = textArabicUthmani.length

        while (idx < length) {
            while (idx < length && textArabicUthmani[idx].isWhitespace()) {
                idx++
            }
            if (idx >= length) break
            val start = idx
            while (idx < length && !textArabicUthmani[idx].isWhitespace()) {
                idx++
            }
            val end = idx
            val wordText = textArabicUthmani.substring(start, end)
            result.add(
                QuranWordEntity(
                    globalWordIndex = globalIdx,
                    surahNumber = surahNumber,
                    ayahNumber = ayahNumber,
                    wordIndex = wordIdx,
                    textArabicUthmani = wordText,
                    charStartInAyah = start,
                    charEndInAyah = end
                )
            )
            wordIdx++
            globalIdx++
        }
        return result
    }
}
