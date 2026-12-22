package com.example.data.engine

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.exp
import kotlin.math.ln

data class DecodedWordConfidence(
    val word: String,
    val confidence: Float
)

data class CtcDecodeResult(
    val textArabic: String,
    val meanConfidence: Float,
    val minTokenConfidence: Float,
    val wordConfidences: List<DecodedWordConfidence>,
    val emittedTokenCount: Int
)

/**
 * Pure Kotlin CTC greedy decoder and SentencePiece vocabulary loader for
 * Tilawi FastConformer (1,025-token vocab with blank ID 1024).
 *
 * Accepts vocab.json in array form (["...", ...]), id->piece map ({"0": "..."}),
 * or piece->id map ({"<unk>": 0, ...}), and computes calibrated token & word confidence.
 */
class FastConformerCtcDecoder(
    private val idToPiece: Map<Int, String>,
    val blankId: Int
) {
    fun decodeGreedyWithConfidence(
        scores: FloatArray,
        numFrames: Int,
        vocabSize: Int
    ): CtcDecodeResult {
        if (numFrames <= 0 || vocabSize <= 0 || scores.size < numFrames * vocabSize) {
            return CtcDecodeResult(
                textArabic = "",
                meanConfidence = 0f,
                minTokenConfidence = 0f,
                wordConfidences = emptyList(),
                emittedTokenCount = 0
            )
        }

        val emittedPieces = mutableListOf<Pair<String, Float>>()
        var prevId = -1

        for (t in 0 until numFrames) {
            val offset = t * vocabSize
            var bestId = blankId
            var bestVal = Float.NEGATIVE_INFINITY
            var maxVal = Float.NEGATIVE_INFINITY

            for (v in 0 until vocabSize) {
                val value = scores[offset + v]
                if (value > maxVal) maxVal = value
                if (value > bestVal) {
                    bestVal = value
                    bestId = v
                }
            }

            if (bestId != blankId && bestId != prevId) {
                val piece = idToPiece[bestId].orEmpty()
                if (piece.isNotEmpty() && !isSpecialToken(piece)) {
                    val prob = frameProbability(scores, offset, vocabSize, bestVal, maxVal)
                    emittedPieces.add(piece to prob)
                }
            }
            prevId = bestId
        }

        if (emittedPieces.isEmpty()) {
            return CtcDecodeResult(
                textArabic = "",
                meanConfidence = 0f,
                minTokenConfidence = 0f,
                wordConfidences = emptyList(),
                emittedTokenCount = 0
            )
        }

        // Reconstruct SentencePiece text and track per-word confidence averages
        val textBuilder = StringBuilder()
        val words = mutableListOf<DecodedWordConfidence>()
        val currentWord = StringBuilder()
        val currentProbs = mutableListOf<Float>()

        fun flushWord() {
            val w = currentWord.toString().trim()
            if (w.isNotEmpty()) {
                val avg = if (currentProbs.isNotEmpty()) currentProbs.average().toFloat() else 0f
                words.add(DecodedWordConfidence(word = w, confidence = avg.coerceIn(0f, 1f)))
            }
            currentWord.clear()
            currentProbs.clear()
        }

        for ((rawPiece, prob) in emittedPieces) {
            val normalized = rawPiece.replace(SENTENCEPIECE_SPACE, ' ')
            textBuilder.append(normalized)

            for (ch in normalized) {
                if (ch.isWhitespace()) {
                    flushWord()
                } else {
                    currentWord.append(ch)
                    currentProbs.add(prob)
                }
            }
        }
        flushWord()

        val cleanedText = textBuilder.toString().replace(Regex("\\s+"), " ").trim()
        val probs = emittedPieces.map { it.second }
        val meanConf = probs.average().toFloat().coerceIn(0f, 1f)
        val minConf = (probs.minOrNull() ?: 0f).coerceIn(0f, 1f)

        return CtcDecodeResult(
            textArabic = cleanedText,
            meanConfidence = meanConf,
            minTokenConfidence = minConf,
            wordConfidences = words,
            emittedTokenCount = emittedPieces.size
        )
    }

    private fun frameProbability(
        scores: FloatArray,
        offset: Int,
        vocabSize: Int,
        bestVal: Float,
        maxVal: Float
    ): Float {
        // FastConformer outputs log-probabilities (<= 0.01). Fallback to softmax if raw logits appear.
        return if (maxVal <= 0.05f) {
            exp(bestVal.toDouble()).toFloat().coerceIn(0f, 1f)
        } else {
            var sumExp = 0.0
            for (v in 0 until vocabSize) {
                sumExp += exp((scores[offset + v] - maxVal).toDouble())
            }
            val logProb = bestVal - maxVal - ln(sumExp.coerceAtLeast(1e-12)).toFloat()
            exp(logProb.toDouble()).toFloat().coerceIn(0f, 1f)
        }
    }

    private fun isSpecialToken(piece: String): Boolean {
        return piece == "<unk>" || piece == "<pad>" || piece == "<s>" || piece == "</s>" ||
            piece == "<blk>" || piece == "<blank>" || piece.equals("blank", ignoreCase = true)
    }

    companion object {
        private const val SENTENCEPIECE_SPACE = '\u2581'

        fun fromFile(vocabFile: File): FastConformerCtcDecoder {
            return fromJsonString(vocabFile.readText(Charsets.UTF_8))
        }

        fun fromJsonString(rawJson: String): FastConformerCtcDecoder {
            val trimmed = rawJson.trim()
            val idToPiece = HashMap<Int, String>(1_100)

            if (trimmed.startsWith("[")) {
                val arr = JSONArray(trimmed)
                for (i in 0 until arr.length()) {
                    idToPiece[i] = arr.optString(i, "")
                }
            } else {
                val obj = JSONObject(trimmed)
                val nestedVocab = obj.optJSONObject("vocab")
                val nestedArray = obj.optJSONArray("vocab") ?: obj.optJSONArray("tokens")
                when {
                    nestedArray != null -> {
                        for (i in 0 until nestedArray.length()) {
                            idToPiece[i] = nestedArray.optString(i, "")
                        }
                    }
                    nestedVocab != null -> parseObjectMap(nestedVocab, idToPiece)
                    else -> parseObjectMap(obj, idToPiece)
                }
            }

            val detectedBlank = idToPiece.entries.firstOrNull { (_, piece) ->
                piece == "<blk>" || piece == "<blank>" || piece.equals("blank", ignoreCase = true)
            }?.key
                ?: when {
                    1024 in idToPiece -> 1024
                    idToPiece.isNotEmpty() -> (idToPiece.keys.maxOrNull() ?: 1024)
                    else -> 1024
                }

            return FastConformerCtcDecoder(idToPiece = idToPiece, blankId = detectedBlank)
        }

        private fun parseObjectMap(obj: JSONObject, out: MutableMap<Int, String>) {
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val keyAsInt = k.toIntOrNull()
                if (keyAsInt != null) {
                    out[keyAsInt] = obj.optString(k, "")
                } else {
                    val valAsInt = obj.optInt(k, Int.MIN_VALUE)
                    if (valAsInt != Int.MIN_VALUE) {
                        out[valAsInt] = k
                    }
                }
            }
        }
    }
}
