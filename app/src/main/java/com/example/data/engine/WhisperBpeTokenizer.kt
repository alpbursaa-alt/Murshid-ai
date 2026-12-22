package com.example.data.engine

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Pure Kotlin byte-level BPE decoder reading Hugging Face's tokenizer.json directly.
 * Properly decodes Whisper's GPT-2 byte-to-unicode mapping back into UTF-8 Arabic text
 * with full Quranic diacritics (tashkeel).
 */
class WhisperBpeTokenizer(
    private val idToToken: Map<Int, String>,
    private val tokenToId: Map<String, Int>,
    private val specialTokenIds: Set<Int>
) {
    private val unicodeToByte: Map<Char, Byte> = buildByteDecoderMap()

    val startOfTranscriptId: Int = tokenToId["<|startoftranscript|>"] ?: 50258
    val endOfTextId: Int = tokenToId["<|endoftext|>"] ?: 50257
    val arabicTokenId: Int = tokenToId["<|ar|>"] ?: 50272
    val transcribeTokenId: Int = tokenToId["<|transcribe|>"] ?: 50359
    val noTimestampsTokenId: Int = tokenToId["<|notimestamps|>"] ?: 50363
    val noSpeechTokenId: Int = tokenToId["<|nospeech|>"] ?: 50362

    fun promptTokenIdsArabic(): LongArray = longArrayOf(
        startOfTranscriptId.toLong(),
        arabicTokenId.toLong(),
        transcribeTokenId.toLong(),
        noTimestampsTokenId.toLong()
    )

    fun isSpecialOrTimestamp(tokenId: Int): Boolean {
        if (tokenId in specialTokenIds) return true
        val tok = idToToken[tokenId] ?: return true
        return tok.startsWith("<|") && tok.endsWith("|>")
    }

    /**
     * Decodes a sequence of Whisper token IDs into clean UTF-8 text (skipping special tokens).
     */
    fun decode(tokenIds: List<Int>): String {
        val bytesOut = ByteArrayOutputStream(tokenIds.size * 4)
        for (id in tokenIds) {
            if (isSpecialOrTimestamp(id)) continue
            val tokenStr = idToToken[id] ?: continue
            for (ch in tokenStr) {
                val b = unicodeToByte[ch]
                if (b != null) {
                    bytesOut.write(b.toInt() and 0xFF)
                } else {
                    // Fallback for any raw unicode character stored directly in vocab
                    val raw = ch.toString().toByteArray(Charsets.UTF_8)
                    bytesOut.write(raw)
                }
            }
        }
        return bytesOut.toByteArray().toString(Charsets.UTF_8).trim()
    }

    companion object {
        fun fromFile(tokenizerJsonFile: File): WhisperBpeTokenizer {
            return fromJsonString(tokenizerJsonFile.readText(Charsets.UTF_8))
        }

        fun fromJsonString(rawJson: String): WhisperBpeTokenizer {
            val root = JSONObject(rawJson)
            val idToToken = HashMap<Int, String>(52_000)
            val tokenToId = HashMap<String, Int>(52_000)
            val specials = HashSet<Int>(1_600)

            val modelObj = root.optJSONObject("model")
            val vocabObj = modelObj?.optJSONObject("vocab")
            if (vocabObj != null) {
                val keys = vocabObj.keys()
                while (keys.hasNext()) {
                    val tok = keys.next()
                    val id = vocabObj.getInt(tok)
                    idToToken[id] = tok
                    tokenToId[tok] = id
                }
            }

            val addedArr = root.optJSONArray("added_tokens")
            if (addedArr != null) {
                for (i in 0 until addedArr.length()) {
                    val item = addedArr.optJSONObject(i) ?: continue
                    val id = item.optInt("id", -1)
                    val content = item.optString("content", "")
                    val isSpecial = item.optBoolean("special", false)
                    if (id >= 0 && content.isNotEmpty()) {
                        idToToken[id] = content
                        tokenToId[content] = id
                        if (isSpecial || (content.startsWith("<|") && content.endsWith("|>"))) {
                            specials.add(id)
                        }
                    }
                }
            }

            return WhisperBpeTokenizer(
                idToToken = idToToken,
                tokenToId = tokenToId,
                specialTokenIds = specials
            )
        }

        /**
         * Exact inverse of OpenAI GPT-2 / Whisper bytes_to_unicode() table.
         */
        private fun buildByteDecoderMap(): Map<Char, Byte> {
            val bs = mutableListOf<Int>()
            for (b in '!'.code..'~'.code) bs.add(b)
            for (b in 0xA1..0xAC) bs.add(b)
            for (b in 0xAE..0xFF) bs.add(b)
            val cs = bs.toMutableList()
            var n = 0
            for (b in 0..255) {
                if (b !in bs) {
                    bs.add(b)
                    cs.add(256 + n)
                    n++
                }
            }
            val map = HashMap<Char, Byte>(256)
            for (i in bs.indices) {
                map[cs[i].toChar()] = bs[i].toByte()
            }
            return map
        }
    }
}
