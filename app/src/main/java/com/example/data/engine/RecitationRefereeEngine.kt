package com.example.data.engine

import com.example.domain.model.AlignedQuranWord
import kotlin.math.max
import kotlin.math.min

enum class RefereeVerdict(val labelTr: String) {
    FAST_ONLY_HIGH_CONF("Tilawi Hızlı Onay"),
    AGREED_CORRECT("Hakem Onayı (İki Model Uyumlu)"),
    AGREED_MISTAKE("Çift Model Hata Teyidi"),
    DISAGREEMENT_WHISPER_OK("Hakem Düzeltmesi (Whisper Doğruladı)"),
    DISAGREEMENT_FAST_OK("Hakem Düzeltmesi (Tilawi Doğruladı)"),
    DISAGREEMENT_UNCERTAIN("Hakemler Kararsız (Tekrar Önerilir)"),
    WHISPER_SINGLE("Whisper Base Kur’an"),
    FAST_SINGLE("Tilawi FastConformer")
}

data class RefereeDecision(
    val selectedTranscriptArabic: String,
    val verdict: RefereeVerdict,
    val usedWhisperReferee: Boolean,
    val confidencePercent: Int,
    val summaryTr: String,
    val sourceLabelTr: String,
    /**
     * Global word indices (relative to alignedWords) where the two models disagreed
     * and the final verdict should avoid a harsh red error, showing amber caution instead.
     */
    val softenToCautionGlobalIndices: Set<Int> = emptySet(),
    /**
     * True when the ensemble confirmed a genuine mistake across both models.
     */
    val confirmedByBothModels: Boolean = false
)

/**
 * Dual-model Cascade Ensemble Referee ("Hakem Sistemi"):
 * Pairs Tilawi FastConformer (CTC acoustic encoder) with Whisper Base Kur'an (attention seq2seq).
 *
 * - Runs FastConformer first for low-latency acoustic tracking & frame-level confidence.
 * - Summons Whisper only when FastConformer detects low confidence, potential mistakes,
 *   omissions, or very short ambiguous phrases (saving battery & latency).
 * - Resolves disagreements transparently to cut false-positive red alerts while confirming
 *   true errors when both distinct neural architectures agree.
 */
class RecitationRefereeEngine(
    private val highConfSkipWhisperThreshold: Float = 0.85f,
    private val summonWhisperConfThreshold: Float = 0.78f,
    private val matchThreshold: Float = 0.78f
) {

    fun shouldSummonWhisperReferee(
        fastResult: FastConformerTranscriptionResult,
        expectedWindowWords: List<AlignedQuranWord>
    ): Boolean {
        if (fastResult.textArabic.isBlank()) return true
        if (fastResult.meanConfidence < summonWhisperConfThreshold) return true
        if (fastResult.wordConfidences.any { it.confidence < 0.65f }) return true

        val spokenTokens = ArabicQuranNormalizer.tokenizeSpoken(fastResult.textArabic)
        if (spokenTokens.isEmpty()) return true
        if (expectedWindowWords.isEmpty()) return true

        // Summon Whisper on short ambiguous utterances (1-2 tokens) so mistakes aren't missed
        if (spokenTokens.size <= 2 && fastResult.meanConfidence < 0.92f) return true

        // Check whether every spoken token matches sequentially with no skip or mismatch
        val windowLimit = min(spokenTokens.size, expectedWindowWords.size)
        for (i in 0 until windowLimit) {
            val sim = ArabicQuranNormalizer.similarity(
                expectedWindowWords[i].textArabicUthmani,
                spokenTokens[i]
            )
            if (sim < matchThreshold) return true
        }

        // FastConformer matched cleanly with high confidence — only skip Whisper above threshold
        return fastResult.meanConfidence < highConfSkipWhisperThreshold
    }

    fun arbitrateDual(
        expectedWindowWords: List<AlignedQuranWord>,
        fastResult: FastConformerTranscriptionResult,
        whisperResult: WhisperTranscriptionResult
    ): RefereeDecision {
        val fastText = fastResult.textArabic.trim()
        val whisperText = whisperResult.textArabic.trim()
        val expectedText = expectedWindowWords.joinToString(" ") { it.textArabicUthmani }

        val fastTokens = ArabicQuranNormalizer.tokenizeSpoken(fastText)
        val whisperTokens = ArabicQuranNormalizer.tokenizeSpoken(whisperText)

        if (fastTokens.isEmpty() && whisperTokens.isEmpty()) {
            return RefereeDecision(
                selectedTranscriptArabic = "",
                verdict = RefereeVerdict.DISAGREEMENT_UNCERTAIN,
                usedWhisperReferee = true,
                confidencePercent = 0,
                summaryTr = "İki model de net ses algılayamadı",
                sourceLabelTr = RefereeVerdict.DISAGREEMENT_UNCERTAIN.labelTr
            )
        }

        if (expectedWindowWords.isEmpty()) {
            val chosen = whisperText.ifBlank { fastText }
            val conf = (fastResult.meanConfidence * 100f).toInt().coerceIn(0, 100)
            return RefereeDecision(
                selectedTranscriptArabic = chosen,
                verdict = RefereeVerdict.AGREED_CORRECT,
                usedWhisperReferee = true,
                confidencePercent = conf,
                summaryTr = "Hakem modu aktif • %$conf güven",
                sourceLabelTr = RefereeVerdict.AGREED_CORRECT.labelTr
            )
        }

        // Compare against prefix of expected window sized to the longest hypothesis (fair comparison on partial ayah reads)
        val prefixLen = max(
            min(max(fastTokens.size, whisperTokens.size), expectedWindowWords.size),
            1
        )
        val expectedSliceText = expectedWindowWords.take(prefixLen).joinToString(" ") { it.textArabicUthmani }

        val simFast = if (fastTokens.isNotEmpty()) {
            ArabicQuranNormalizer.similarity(expectedSliceText, fastText)
        } else 0f
        val simWhisper = if (whisperTokens.isNotEmpty()) {
            ArabicQuranNormalizer.similarity(expectedSliceText, whisperText)
        } else 0f
        val agreementFW = if (fastTokens.isNotEmpty() && whisperTokens.isNotEmpty()) {
            ArabicQuranNormalizer.similarity(fastText, whisperText)
        } else 0f

        val fastMatchesAll = fastTokens.isNotEmpty() && simFast >= matchThreshold &&
            allSequentialMatch(fastTokens, expectedWindowWords)
        val whisperMatchesAll = whisperTokens.isNotEmpty() && simWhisper >= matchThreshold &&
            allSequentialMatch(whisperTokens, expectedWindowWords)

        val disputedIndices = findDisagreedWordIndices(
            expectedWindowWords = expectedWindowWords.take(prefixLen),
            fastTokens = fastTokens,
            whisperTokens = whisperTokens
        )
        val allMismatchesAgreed = disputedIndices.isEmpty() && agreementFW >= 0.68f

        val fastConfPct = (fastResult.meanConfidence * 100f).toInt().coerceIn(0, 100)

        return when {
            // 1. Both models agree the learner recited correctly -> prefer Whisper vocalized text (better harakat coverage)
            fastMatchesAll && whisperMatchesAll -> {
                val blendedConf = ((fastResult.meanConfidence * 0.45f + max(simWhisper, 0.90f) * 0.55f) * 100f)
                    .toInt().coerceIn(0, 100)
                RefereeDecision(
                    selectedTranscriptArabic = whisperText.ifBlank { fastText },
                    verdict = RefereeVerdict.AGREED_CORRECT,
                    usedWhisperReferee = true,
                    confidencePercent = blendedConf,
                    summaryTr = "Hakem Onayı: İki model uyumlu (%$blendedConf)",
                    sourceLabelTr = "Hakem Onayı • Tilawi + Whisper"
                )
            }

            // 2. Whisper clearly hears expected ayah, FastConformer stumbled -> suppress false red alert
            whisperMatchesAll && !fastMatchesAll -> {
                val conf = ((max(simWhisper, 0.85f) * 0.65f + fastResult.meanConfidence * 0.35f) * 100f)
                    .toInt().coerceIn(0, 100)
                RefereeDecision(
                    selectedTranscriptArabic = whisperText,
                    verdict = RefereeVerdict.DISAGREEMENT_WHISPER_OK,
                    usedWhisperReferee = true,
                    confidencePercent = conf,
                    summaryTr = "Hakem Düzeltmesi: Whisper doğruladı (%$conf)",
                    sourceLabelTr = "Hakem • Whisper Doğruladı"
                )
            }

            // 3. FastConformer confidently matches expected ayah, Whisper missed/hallucinated -> protect learner
            fastMatchesAll && !whisperMatchesAll && fastResult.meanConfidence >= 0.80f -> {
                RefereeDecision(
                    selectedTranscriptArabic = fastText,
                    verdict = RefereeVerdict.DISAGREEMENT_FAST_OK,
                    usedWhisperReferee = true,
                    confidencePercent = fastConfPct,
                    summaryTr = "Hakem Düzeltmesi: Tilawi yüksek güvenle doğruladı (%$fastConfPct)",
                    sourceLabelTr = "Hakem • Tilawi Doğruladı"
                )
            }

            // 4. Both models disagree with expected AND agree word-for-word on the mistake -> HIGH-CONFIDENCE mistake!
            allMismatchesAgreed || (simFast < 0.45f && simWhisper < 0.45f && agreementFW >= 0.68f && expectedText.isNotBlank()) -> {
                val conf = (((1f - max(simFast, simWhisper)) * 0.5f + max(agreementFW, 0.5f) * 0.5f) * 100f)
                    .toInt().coerceIn(50, 99)
                RefereeDecision(
                    selectedTranscriptArabic = whisperText.ifBlank { fastText },
                    verdict = RefereeVerdict.AGREED_MISTAKE,
                    usedWhisperReferee = true,
                    confidencePercent = conf,
                    summaryTr = "Çift Model Teyidi: Kelime/okuma farkı tespit edildi (%$conf)",
                    sourceLabelTr = "Çift Model Hata Teyidi (Tilawi + Whisper)",
                    confirmedByBothModels = true
                )
            }

            // 5. Models disagree on at least one mismatched word -> Uncertain / Soften to amber caution!
            else -> {
                val chosen = if (simWhisper >= simFast && whisperText.isNotBlank()) whisperText else fastText
                val conf = ((max(simFast, simWhisper) * 0.6f + fastResult.meanConfidence * 0.4f) * 100f)
                    .toInt().coerceIn(25, 80)
                RefereeDecision(
                    selectedTranscriptArabic = chosen,
                    verdict = RefereeVerdict.DISAGREEMENT_UNCERTAIN,
                    usedWhisperReferee = true,
                    confidencePercent = conf,
                    summaryTr = "Hakemler kararsız • Sarı kelimeleri net okuyun (%$conf)",
                    sourceLabelTr = "Hakemler Kararsız • Kontrol Önerisi",
                    softenToCautionGlobalIndices = disputedIndices
                )
            }
        }
    }

    fun fastOnlyHighConfidenceDecision(fastResult: FastConformerTranscriptionResult): RefereeDecision {
        val conf = (fastResult.meanConfidence * 100f).toInt().coerceIn(0, 100)
        return RefereeDecision(
            selectedTranscriptArabic = fastResult.textArabic.trim(),
            verdict = RefereeVerdict.FAST_ONLY_HIGH_CONF,
            usedWhisperReferee = false,
            confidencePercent = conf,
            summaryTr = "Tilawi Hızlı Onay (%$conf güven)",
            sourceLabelTr = "Tilawi FastConformer • Yüksek Güven"
        )
    }

    fun fastSingleDecision(fastResult: FastConformerTranscriptionResult): RefereeDecision {
        val conf = (fastResult.meanConfidence * 100f).toInt().coerceIn(0, 100)
        return RefereeDecision(
            selectedTranscriptArabic = fastResult.textArabic.trim(),
            verdict = RefereeVerdict.FAST_SINGLE,
            usedWhisperReferee = false,
            confidencePercent = conf,
            summaryTr = "Tilawi FastConformer (%$conf güven)",
            sourceLabelTr = "Tilawi FastConformer (ONNX CTC)"
        )
    }

    fun whisperSingleDecision(whisperResult: WhisperTranscriptionResult): RefereeDecision {
        return RefereeDecision(
            selectedTranscriptArabic = whisperResult.textArabic.trim(),
            verdict = RefereeVerdict.WHISPER_SINGLE,
            usedWhisperReferee = true,
            confidencePercent = 0,
            summaryTr = "Whisper Base Kur’an (${whisperResult.latencyMs} ms)",
            sourceLabelTr = WhisperModelManager.MODEL_DISPLAY_NAME_TR
        )
    }

    private fun allSequentialMatch(
        spokenTokens: List<String>,
        expectedWindowWords: List<AlignedQuranWord>
    ): Boolean {
        if (spokenTokens.isEmpty() || expectedWindowWords.isEmpty()) return false
        val limit = min(spokenTokens.size, expectedWindowWords.size)
        for (i in 0 until limit) {
            if (ArabicQuranNormalizer.similarity(expectedWindowWords[i].textArabicUthmani, spokenTokens[i]) < matchThreshold) {
                return false
            }
        }
        return true
    }

    private fun findDisagreedWordIndices(
        expectedWindowWords: List<AlignedQuranWord>,
        fastTokens: List<String>,
        whisperTokens: List<String>
    ): Set<Int> {
        val out = mutableSetOf<Int>()
        for (i in expectedWindowWords.indices) {
            val exp = expectedWindowWords[i].textArabicUthmani
            val fastTok = fastTokens.getOrNull(i)
            val whisperTok = whisperTokens.getOrNull(i)
            val fastSim = fastTok?.let { ArabicQuranNormalizer.similarity(exp, it) } ?: 0f
            val whisperSim = whisperTok?.let { ArabicQuranNormalizer.similarity(exp, it) } ?: 0f
            val fastOk = fastSim >= matchThreshold
            val whisperOk = whisperSim >= matchThreshold
            val pairSim = when {
                fastTok == null && whisperTok == null -> 1f
                fastTok == null || whisperTok == null -> 0f
                else -> ArabicQuranNormalizer.similarity(fastTok, whisperTok)
            }
            // Mark disputed when one model passes and the other fails, OR both diverge from expected with DIFFERENT words
            if (fastOk != whisperOk || (!fastOk && !whisperOk && pairSim < 0.72f)) {
                out.add(expectedWindowWords[i].globalIndex)
            }
        }
        return out
    }
}
