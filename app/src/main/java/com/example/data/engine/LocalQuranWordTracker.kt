package com.example.data.engine

import com.example.domain.model.AlignedQuranWord
import com.example.domain.model.FindingCategory
import com.example.domain.model.RecitationFinding
import com.example.domain.model.WordAlignmentStatus
import java.util.UUID

data class TrackingUpdate(
    val updatedWords: List<AlignedQuranWord>,
    val currentWordGlobalIndex: Int,
    val currentAyahNumber: Int,
    val newFindings: List<RecitationFinding>,
    val newlyRecognizedCount: Int,
    val scorePercent: Int?,
    val completedRange: Boolean
)

/**
 * Tarteel-style local streaming word-by-word Quran tracker.
 * Processes partial and final Arabic ASR transcripts dynamically:
 * - Highlights matched words Emerald immediately and advances the active cursor.
 * - Uses a lookahead window (up to 4 words) to detect skipped words (Red/OMITTED) without getting stuck.
 * - Flags substituted words (Red/WRONG_WORD) with the actual spoken Arabic word ("Duyulan").
 * - Supports self-correction: re-reading a marked error word correctly turns it back to Emerald.
 */
class LocalQuranWordTracker(
    private val exactMatchThreshold: Float = 0.78f,
    private val closePronunciationThreshold: Float = 0.45f,
    private val lookaheadWindow: Int = 4,
    private val sourceLabelTr: String = "Whisper Base Kur’an (ONNX • Çevrimdışı)"
) {
    private var cursorGlobalIndex: Int = 0
    private var lastUtteranceId: Int = -1
    private var utteranceStartCursor: Int = 0
    private var utteranceBaseWords: List<AlignedQuranWord>? = null
    private val processedFinalUtterances = mutableSetOf<Int>()

    fun reset(startGlobalIndex: Int = 0) {
        cursorGlobalIndex = startGlobalIndex.coerceAtLeast(0)
        lastUtteranceId = -1
        utteranceStartCursor = cursorGlobalIndex
        utteranceBaseWords = null
        processedFinalUtterances.clear()
    }

    fun jumpToWord(globalIndex: Int) {
        cursorGlobalIndex = globalIndex.coerceAtLeast(0)
        lastUtteranceId = -1
        utteranceStartCursor = cursorGlobalIndex
        utteranceBaseWords = null
    }

    /**
     * Feeds a partial or final Arabic transcript for an audio utterance.
     * Both rolling partial snapshots and the final VAD/submit result for the same utterance
     * MUST share the same [utteranceId]. Each update re-aligns cleanly from that utterance's
     * starting cursor snapshot, so revised Whisper tokens update in place without duplicate drift.
     */
    fun processTranscript(
        utteranceId: Int,
        transcriptArabic: String,
        isFinal: Boolean,
        words: List<AlignedQuranWord>,
        timestampSeconds: Int,
        sourceLabelOverrideTr: String? = null,
        softenToCautionGlobalIndices: Set<Int> = emptySet(),
        confirmedByBothModels: Boolean = false
    ): TrackingUpdate {
        val activeSourceLabel = sourceLabelOverrideTr ?: sourceLabelTr
        if (words.isEmpty()) {
            return TrackingUpdate(words, -1, 1, emptyList(), 0, null, false)
        }
        if (utteranceId in processedFinalUtterances) {
            val activeWord = words.getOrNull(cursorGlobalIndex.coerceIn(0, words.lastIndex)) ?: words.last()
            return TrackingUpdate(words, cursorGlobalIndex, activeWord.ayahNumber, emptyList(), 0, computeScore(words), cursorGlobalIndex >= words.size)
        }

        if (utteranceId != lastUtteranceId || utteranceBaseWords == null || utteranceBaseWords!!.size != words.size) {
            lastUtteranceId = utteranceId
            utteranceStartCursor = cursorGlobalIndex.coerceIn(0, words.size)
            utteranceBaseWords = words.toList()
        }

        // Always align the full hypothesis from this utterance's starting snapshot so Whisper revisions are seamless
        cursorGlobalIndex = utteranceStartCursor
        val mutableWords = utteranceBaseWords!!.toMutableList()
        val newTokens = ArabicQuranNormalizer.tokenizeSpoken(transcriptArabic)

        if (isFinal) {
            processedFinalUtterances.add(utteranceId)
        }

        if (newTokens.isEmpty()) {
            val activeWord = mutableWords.getOrNull(cursorGlobalIndex.coerceIn(0, mutableWords.lastIndex)) ?: mutableWords.last()
            return TrackingUpdate(
                updatedWords = mutableWords,
                currentWordGlobalIndex = cursorGlobalIndex.coerceAtMost(mutableWords.lastIndex),
                currentAyahNumber = activeWord.ayahNumber,
                newFindings = emptyList(),
                newlyRecognizedCount = 0,
                scorePercent = computeScore(mutableWords),
                completedRange = cursorGlobalIndex >= mutableWords.size
            )
        }

        val findings = mutableListOf<RecitationFinding>()
        var newlyRecognized = 0

        for (spokenRaw in newTokens) {
            if (cursorGlobalIndex >= mutableWords.size) {
                // Already finished the range; allow self-correction of last error if re-read
                trySelfCorrectRecentWord(spokenRaw, mutableWords, lookback = 4)?.let {
                    newlyRecognized++
                }
                continue
            }

            // 1) Check self-correction of the immediately previous wrong/omitted word first
            if (cursorGlobalIndex > 0) {
                val corrected = trySelfCorrectRecentWord(spokenRaw, mutableWords, lookback = 2)
                if (corrected != null) {
                    newlyRecognized++
                    continue
                }
            }

            // 2) Direct match against current expected word
            val currentWord = mutableWords[cursorGlobalIndex]
            val directSim = ArabicQuranNormalizer.similarity(currentWord.textArabicUthmani, spokenRaw)

            if (directSim >= exactMatchThreshold) {
                val harakatDiff = if (isFinal) {
                    ArabicQuranNormalizer.hasSignificantHarakatDifference(
                        expectedUthmani = currentWord.textArabicUthmani,
                        spokenVocalized = spokenRaw
                    )
                } else null

                val makhrajDiff = if (isFinal && directSim < 1.0f) {
                    ArabicPhoneticMatcher.match(currentWord.textArabicUthmani, spokenRaw)
                        .takeIf { it.makhrajTipTr != null }
                } else null

                when {
                    makhrajDiff != null -> {
                        mutableWords[cursorGlobalIndex] = currentWord.copy(
                            status = WordAlignmentStatus.NEEDS_ATTENTION,
                            heardWordArabic = spokenRaw
                        )
                        findings.add(
                            buildMakhrajFinding(
                                word = currentWord,
                                spokenArabic = spokenRaw,
                                match = makhrajDiff,
                                timestampSeconds = timestampSeconds,
                                sourceLabelOverrideTr = activeSourceLabel
                            )
                        )
                    }
                    harakatDiff != null -> {
                        mutableWords[cursorGlobalIndex] = currentWord.copy(
                            status = WordAlignmentStatus.NEEDS_ATTENTION,
                            heardWordArabic = spokenRaw
                        )
                        findings.add(
                            buildHarakatFinding(
                                word = currentWord,
                                spokenArabic = spokenRaw,
                                harakatDetailTr = harakatDiff,
                                timestampSeconds = timestampSeconds,
                                sourceLabelOverrideTr = activeSourceLabel
                            )
                        )
                    }
                    else -> {
                        mutableWords[cursorGlobalIndex] = currentWord.copy(
                            status = WordAlignmentStatus.RECOGNIZED,
                            heardWordArabic = spokenRaw
                        )
                        newlyRecognized++
                    }
                }
                cursorGlobalIndex++
                markActiveCursor(mutableWords)
                continue
            }

            // 3) Lookahead search (up to 4 words) to detect skipped words smoothly
            var bestJumpOffset = -1
            var bestJumpSim = 0f
            val maxLookahead = minOf(lookaheadWindow, mutableWords.size - 1 - cursorGlobalIndex)
            for (offset in 1..maxLookahead) {
                val candidate = mutableWords[cursorGlobalIndex + offset]
                val sim = ArabicQuranNormalizer.similarity(candidate.textArabicUthmani, spokenRaw)
                if (sim >= exactMatchThreshold && sim > bestJumpSim) {
                    bestJumpSim = sim
                    bestJumpOffset = offset
                }
            }

            if (bestJumpOffset > 0) {
                // Mark skipped word(s) as OMITTED and jump past the matched word
                for (skipIdx in cursorGlobalIndex until (cursorGlobalIndex + bestJumpOffset)) {
                    val skipped = mutableWords[skipIdx]
                    mutableWords[skipIdx] = skipped.copy(
                        status = WordAlignmentStatus.OMITTED,
                        heardWordArabic = null
                    )
                    findings.add(
                        buildOmittedFinding(
                            word = skipped,
                            timestampSeconds = timestampSeconds,
                            sourceLabelOverrideTr = activeSourceLabel,
                            confirmedByBothModels = confirmedByBothModels
                        )
                    )
                }
                val matchedIdx = cursorGlobalIndex + bestJumpOffset
                val matchedWord = mutableWords[matchedIdx]
                mutableWords[matchedIdx] = matchedWord.copy(
                    status = WordAlignmentStatus.RECOGNIZED,
                    heardWordArabic = spokenRaw
                )
                newlyRecognized++
                cursorGlobalIndex = matchedIdx + 1
                markActiveCursor(mutableWords)
                continue
            }

            // 4) No exact match or lookahead jump => check makharij phonetic proximity and referee disagreement!
            // During partial hypotheses only flag definitively on final or clearly different token
            val phoneticMatch = ArabicPhoneticMatcher.match(currentWord.textArabicUthmani, spokenRaw)
            val isMakhrajSwap = phoneticMatch.similarity >= 0.72f && phoneticMatch.makhrajTipTr != null
            val isSoftenedByReferee = currentWord.globalIndex in softenToCautionGlobalIndices
            val isClose = isMakhrajSwap || isSoftenedByReferee || directSim >= closePronunciationThreshold
            val status = when {
                isSoftenedByReferee && !isMakhrajSwap -> WordAlignmentStatus.NEEDS_ATTENTION
                isClose -> WordAlignmentStatus.NEEDS_ATTENTION
                else -> WordAlignmentStatus.WRONG_WORD
            }
            if (isFinal || !isClose) {
                mutableWords[cursorGlobalIndex] = currentWord.copy(
                    status = status,
                    heardWordArabic = spokenRaw
                )
                findings.add(
                    if (isMakhrajSwap) {
                        buildMakhrajFinding(
                            word = currentWord,
                            spokenArabic = spokenRaw,
                            match = phoneticMatch,
                            timestampSeconds = timestampSeconds,
                            sourceLabelOverrideTr = activeSourceLabel
                        )
                    } else {
                        buildMismatchFinding(
                            word = currentWord,
                            spokenArabic = spokenRaw,
                            isClosePronunciation = isClose,
                            timestampSeconds = timestampSeconds,
                            sourceLabelOverrideTr = activeSourceLabel,
                            softenedByDisagreement = isSoftenedByReferee,
                            confirmedByBothModels = confirmedByBothModels
                        )
                    }
                )
                if (!isFinal && isClose) {
                    // keep cursor so next partial update can confirm it
                } else {
                    cursorGlobalIndex++
                    markActiveCursor(mutableWords)
                }
            } else {
                // Partial hypothesis is close to target; wait for next frame/final result
                mutableWords[cursorGlobalIndex] = currentWord.copy(
                    status = WordAlignmentStatus.ACTIVE,
                    heardWordArabic = spokenRaw
                )
            }
        }

        val clampedIdx = cursorGlobalIndex.coerceIn(0, mutableWords.lastIndex)
        val activeAyahNum = mutableWords[clampedIdx].ayahNumber

        return TrackingUpdate(
            updatedWords = mutableWords,
            currentWordGlobalIndex = if (cursorGlobalIndex >= mutableWords.size) -1 else clampedIdx,
            currentAyahNumber = activeAyahNum,
            newFindings = findings,
            newlyRecognizedCount = newlyRecognized,
            scorePercent = computeScore(mutableWords),
            completedRange = cursorGlobalIndex >= mutableWords.size
        )
    }

    private fun trySelfCorrectRecentWord(
        spokenRaw: String,
        mutableWords: MutableList<AlignedQuranWord>,
        lookback: Int
    ): Int? {
        val start = (cursorGlobalIndex - lookback).coerceAtLeast(0)
        val end = (cursorGlobalIndex - 1).coerceAtMost(mutableWords.lastIndex)
        for (i in end downTo start) {
            val candidate = mutableWords[i]
            val isError = candidate.status == WordAlignmentStatus.WRONG_WORD ||
                candidate.status == WordAlignmentStatus.OMITTED ||
                candidate.status == WordAlignmentStatus.NEEDS_ATTENTION
            if (!isError) continue
            if (ArabicQuranNormalizer.similarity(candidate.textArabicUthmani, spokenRaw) >= exactMatchThreshold) {
                mutableWords[i] = candidate.copy(
                    status = WordAlignmentStatus.RECOGNIZED,
                    heardWordArabic = spokenRaw
                )
                return i
            }
        }
        return null
    }

    private fun markActiveCursor(mutableWords: MutableList<AlignedQuranWord>) {
        if (cursorGlobalIndex in mutableWords.indices) {
            val target = mutableWords[cursorGlobalIndex]
            if (target.status == WordAlignmentStatus.PENDING) {
                mutableWords[cursorGlobalIndex] = target.copy(status = WordAlignmentStatus.ACTIVE)
            }
        }
    }

    private fun computeScore(words: List<AlignedQuranWord>): Int? {
        val evaluated = words.filter {
            it.status == WordAlignmentStatus.RECOGNIZED ||
                it.status == WordAlignmentStatus.OMITTED ||
                it.status == WordAlignmentStatus.WRONG_WORD ||
                it.status == WordAlignmentStatus.NEEDS_ATTENTION
        }
        if (evaluated.isEmpty()) return null
        val earned = evaluated.sumOf { w ->
            when (w.status) {
                WordAlignmentStatus.RECOGNIZED -> 1.0
                WordAlignmentStatus.NEEDS_ATTENTION -> 0.65
                else -> 0.0
            }
        }
        return ((earned / evaluated.size.toDouble()) * 100.0).toInt().coerceIn(0, 100)
    }

    private fun buildOmittedFinding(
        word: AlignedQuranWord,
        timestampSeconds: Int,
        sourceLabelOverrideTr: String = sourceLabelTr,
        confirmedByBothModels: Boolean = false
    ): RecitationFinding {
        val tajweedHint = ArabicQuranNormalizer.detectTajweedReminderTr(word.textArabicUthmani)
        return RecitationFinding(
            id = "loc_omit_${word.ayahNumber}_${word.wordIndexInAyah}_${UUID.randomUUID().toString().take(5)}",
            timestampSeconds = timestampSeconds,
            surahNumber = word.surahNumber,
            ayahNumber = word.ayahNumber,
            wordIndex = word.wordIndexInAyah,
            wordArabic = word.textArabicUthmani,
            expectedWordArabic = word.textArabicUthmani,
            heardWordArabic = null,
            category = FindingCategory.CONFIRMED_TEXTUAL_MISTAKE,
            confidenceLabelTr = if (confirmedByBothModels) "Çift Model Teyidi • Atlama" else "Yerel Kelime Eşleşme",
            titleTr = "Atlanan Kelime (${word.ayahNumber}:${word.wordIndexInAyah})",
            explanationTr = "Bu kelime okuma sırasında atlandı. Sonraki kelimeden takip devam etti.",
            correctionTipTr = buildString {
                append("Ayeti bir kelime geriden alarak '${word.textArabicUthmani}' kelimesiyle birlikte tekrar okuyun.")
                tajweedHint?.let { append(" (${it.second})") }
            },
            ruleNameTr = tajweedHint?.first,
            sourceLabelTr = sourceLabelOverrideTr,
            isMockData = false
        )
    }

    private fun buildHarakatFinding(
        word: AlignedQuranWord,
        spokenArabic: String,
        harakatDetailTr: String,
        timestampSeconds: Int,
        sourceLabelOverrideTr: String = sourceLabelTr
    ): RecitationFinding {
        val tajweedHint = ArabicQuranNormalizer.detectTajweedReminderTr(word.textArabicUthmani)
        return RecitationFinding(
            id = "nn_hrk_${word.ayahNumber}_${word.wordIndexInAyah}_${UUID.randomUUID().toString().take(5)}",
            timestampSeconds = timestampSeconds,
            surahNumber = word.surahNumber,
            ayahNumber = word.ayahNumber,
            wordIndex = word.wordIndexInAyah,
            wordArabic = word.textArabicUthmani,
            expectedWordArabic = word.textArabicUthmani,
            heardWordArabic = spokenArabic,
            category = FindingCategory.POSSIBLE_PRONUNCIATION_MISTAKE,
            confidenceLabelTr = "Sinir Ağı • Hareke Kontrolü",
            titleTr = "Hareke / Yakın Telaffuz Uyarısı",
            explanationTr = "Kelime doğru ancak $harakatDetailTr",
            correctionTipTr = buildString {
                append("Kâri sesinden '${word.textArabicUthmani}' kelimesinin harekelerini dinleyip yavaşça tekrar edin; doğru okursanız otomatik yeşile döner.")
                tajweedHint?.let { append(" (${it.second})") }
            },
            ruleNameTr = tajweedHint?.first ?: "Hareke Uyumu",
            sourceLabelTr = sourceLabelOverrideTr,
            isMockData = false
        )
    }

    private fun buildMakhrajFinding(
        word: AlignedQuranWord,
        spokenArabic: String,
        match: PhoneticMatchResult,
        timestampSeconds: Int,
        sourceLabelOverrideTr: String = sourceLabelTr
    ): RecitationFinding {
        val tajweedHint = ArabicQuranNormalizer.detectTajweedReminderTr(word.textArabicUthmani)
        val pairLabel = if (match.expectedChar != null && match.heardChar != null) {
            "'${match.expectedChar}' ↔ '${match.heardChar}'"
        } else {
            "Yakın Harf Çıkışı"
        }
        val makhrajTip = match.makhrajTipTr ?: "Benzer harf çıkışlarını (mahreçleri) ayırt ederek tekrar okuyun."
        return RecitationFinding(
            id = "nn_mkh_${word.ayahNumber}_${word.wordIndexInAyah}_${UUID.randomUUID().toString().take(5)}",
            timestampSeconds = timestampSeconds,
            surahNumber = word.surahNumber,
            ayahNumber = word.ayahNumber,
            wordIndex = word.wordIndexInAyah,
            wordArabic = word.textArabicUthmani,
            expectedWordArabic = word.textArabicUthmani,
            heardWordArabic = spokenArabic,
            category = FindingCategory.POSSIBLE_PRONUNCIATION_MISTAKE,
            confidenceLabelTr = "Sinir Ağı • Mahreç Analizi ($pairLabel)",
            titleTr = "Mahreç / Yakın Telaffuz Uyarısı",
            explanationTr = "Duyulan '$spokenArabic' ile beklenen '${word.textArabicUthmani}' arasında yakın harf ($pairLabel) farkı algılandı.",
            correctionTipTr = buildString {
                append(makhrajTip)
                tajweedHint?.let { append(" (${it.second})") }
            },
            ruleNameTr = "Mahreç • $pairLabel",
            sourceLabelTr = sourceLabelOverrideTr,
            isMockData = false
        )
    }

    private fun buildMismatchFinding(
        word: AlignedQuranWord,
        spokenArabic: String,
        isClosePronunciation: Boolean,
        timestampSeconds: Int,
        sourceLabelOverrideTr: String = sourceLabelTr,
        softenedByDisagreement: Boolean = false,
        confirmedByBothModels: Boolean = false
    ): RecitationFinding {
        val tajweedHint = ArabicQuranNormalizer.detectTajweedReminderTr(word.textArabicUthmani)
        val category = when {
            softenedByDisagreement -> FindingCategory.UNCERTAIN_AUDIO
            isClosePronunciation -> FindingCategory.POSSIBLE_PRONUNCIATION_MISTAKE
            else -> FindingCategory.CONFIRMED_TEXTUAL_MISTAKE
        }
        return RecitationFinding(
            id = "nn_mis_${word.ayahNumber}_${word.wordIndexInAyah}_${UUID.randomUUID().toString().take(5)}",
            timestampSeconds = timestampSeconds,
            surahNumber = word.surahNumber,
            ayahNumber = word.ayahNumber,
            wordIndex = word.wordIndexInAyah,
            wordArabic = word.textArabicUthmani,
            expectedWordArabic = word.textArabicUthmani,
            heardWordArabic = spokenArabic,
            category = category,
            confidenceLabelTr = when {
                softenedByDisagreement -> "Hakemler Kararsız • Kontrol"
                confirmedByBothModels -> "Çift Model Hata Teyidi"
                isClosePronunciation -> "Sinir Ağı • Yakın Telaffuz"
                else -> "Sinir Ağı • Kelime Eşleşme"
            },
            titleTr = when {
                softenedByDisagreement -> "Kontrol Önerisi (Modeller Farklı Duydu)"
                isClosePronunciation -> "Kelime Telaffuzunu Kontrol Edin"
                confirmedByBothModels -> "Farklı Kelime Okundu (Çift Teyit)"
                else -> "Farklı Kelime Okundu"
            },
            explanationTr = when {
                softenedByDisagreement ->
                    "Tilawi ve Whisper modelleri bu kelimede farklı sonuç üretti (beklenen '${word.textArabicUthmani}', duyulan '$spokenArabic'). Kesin hata sayılmadı."
                isClosePronunciation ->
                    "Duyulan '$spokenArabic' kelimesi beklenen '${word.textArabicUthmani}' kelimesine benziyor ancak tam eşleşmedi."
                else ->
                    "Beklenen kelime '${word.textArabicUthmani}' iken kayıtta '$spokenArabic' algılandı."
            },
            correctionTipTr = buildString {
                append("Kâriyi dinleyerek '${word.textArabicUthmani}' kelimesini yavaşça tekrar okuyun; doğru okursanız otomatik yeşile döner.")
                tajweedHint?.let { append(" (${it.second})") }
            },
            ruleNameTr = tajweedHint?.first,
            sourceLabelTr = sourceLabelOverrideTr,
            isMockData = false
        )
    }
}
