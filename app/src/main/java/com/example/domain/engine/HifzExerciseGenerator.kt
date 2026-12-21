package com.example.domain.engine

import com.example.domain.model.Ayah
import com.example.domain.model.HintStage
import com.example.domain.model.RandomTestQuestion
import com.example.domain.model.WordBlankQuestion
import kotlin.random.Random

/**
 * Pure generator for Hifz Coach exercises operating STRICTLY on verified local Quran Ayah lists.
 * Never fabricates or paraphrases Quranic text.
 */
object HifzExerciseGenerator {

    fun filterAyahRange(ayahs: List<Ayah>, startAyah: Int, endAyah: Int): List<Ayah> {
        if (ayahs.isEmpty()) return emptyList()
        val safeStart = minOf(startAyah, endAyah).coerceAtLeast(1)
        val safeEnd = maxOf(startAyah, endAyah).coerceAtLeast(safeStart)
        return ayahs
            .filter { it.numberInSurah in safeStart..safeEnd }
            .sortedBy { it.numberInSurah }
    }

    fun buildProgressiveHintText(ayah: Ayah, stage: HintStage): String? {
        val words = ayah.wordsArabic
        if (words.isEmpty()) return null
        return when (stage) {
            HintStage.HIDDEN -> null
            HintStage.FIRST_WORD -> words.first() + if (words.size > 1) "  ..." else ""
            HintStage.HALF_VERSE -> {
                val count = ((words.size + 1) / 2).coerceAtLeast(1)
                words.take(count).joinToString(" ") + if (count < words.size) "  ..." else ""
            }
            HintStage.FULL_TEXT -> ayah.textArabicUthmani
        }
    }

    fun createWordCompletionQuestion(
        targetAyah: Ayah,
        distractorPoolAyahs: List<Ayah>,
        optionCount: Int = 4,
        random: Random = Random.Default
    ): WordBlankQuestion? {
        val words = targetAyah.wordsArabic
        if (words.size < 2) return null

        // Prefer hiding a non-first word when possible so learner has context.
        val blankIdx = if (words.size > 2) random.nextInt(1, words.size) else random.nextInt(words.size)
        val correctWord = words[blankIdx]

        val distractorCandidates = distractorPoolAyahs
            .flatMap { it.wordsArabic }
            .filter { it.isNotBlank() && it != correctWord }
            .distinct()
            .shuffled(random)
            .take((optionCount - 1).coerceAtLeast(0))

        val options = (listOf(correctWord) + distractorCandidates).shuffled(random)
        return WordBlankQuestion(
            ayah = targetAyah,
            words = words,
            blankIndex = blankIdx,
            correctWord = correctWord,
            options = options
        )
    }

    fun createRandomAyahQuestion(
        rangeAyahs: List<Ayah>,
        isTransitionMode: Boolean,
        excludeAyahNumber: Int? = null,
        random: Random = Random.Default
    ): RandomTestQuestion? {
        if (rangeAyahs.isEmpty()) return null

        // For continuation & transition tests we prefer ayahs that have a following ayah.
        val pairs = rangeAyahs.zipWithNext()
        if (pairs.isEmpty()) {
            val single = rangeAyahs.first()
            return RandomTestQuestion(
                promptAyah = single,
                targetNextAyah = null,
                isTransitionMode = false,
                promptTextArabic = single.wordsArabic.firstOrNull().orEmpty(),
                expectedAnswerArabic = single.textArabicUthmani
            )
        }

        val candidates = pairs.filter { it.first.numberInSurah != excludeAyahNumber }.ifEmpty { pairs }
        val (promptAyah, nextAyah) = candidates[random.nextInt(candidates.size)]

        val promptText = if (isTransitionMode) {
            val tailWords = promptAyah.wordsArabic.takeLast(minOf(2, promptAyah.wordsArabic.size))
            "... " + tailWords.joinToString(" ")
        } else {
            promptAyah.textArabicUthmani
        }

        val expectedAnswer = if (isTransitionMode) {
            val headWords = nextAyah.wordsArabic.take(minOf(3, nextAyah.wordsArabic.size))
            headWords.joinToString(" ") + if (nextAyah.wordsArabic.size > 3) " ..." else ""
        } else {
            nextAyah.textArabicUthmani
        }

        return RandomTestQuestion(
            promptAyah = promptAyah,
            targetNextAyah = nextAyah,
            isTransitionMode = isTransitionMode,
            promptTextArabic = promptText,
            expectedAnswerArabic = expectedAnswer
        )
    }
}
