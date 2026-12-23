package com.example.data.engine

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.nio.FloatBuffer
import java.nio.LongBuffer
import kotlin.math.min

data class WhisperConfig(
    val numDecoderLayers: Int = 6,
    val decoderAttentionHeads: Int = 8,
    val dModel: Int = 512,
    val headDim: Int = 64,
    val vocabSize: Int = 51865,
    val eosTokenId: Int = 50257
)

data class WhisperTranscriptionResult(
    val textArabic: String,
    val latencyMs: Long,
    val tokenCount: Int,
    val avgLogProb: Float = 0f,
    val noSpeechProb: Float = 0f,
    val filteredAsSilence: Boolean = false
)

/**
 * Genuine on-device neural network ASR engine powered by Microsoft ONNX Runtime
 * running the quantized Apache-2.0 tarteel-ai/whisper-base-ar-quran model.
 * - Zero cloud calls, zero API keys, 100% private offline inference.
 * - Dynamically inspects merged decoder KV-cache tensor names for full Optimum compatibility.
 * - Thread-safe session lifecycle with explicit cleanup of native ONNX tensors.
 */
class WhisperOnnxEngine(
    private val modelManager: WhisperModelManager
) {
    private val mutex = Mutex()

    @Volatile
    private var ortEnv: OrtEnvironment? = null
    @Volatile
    private var encoderSession: OrtSession? = null
    @Volatile
    private var decoderSession: OrtSession? = null
    @Volatile
    private var tokenizer: WhisperBpeTokenizer? = null
    @Volatile
    private var config: WhisperConfig = WhisperConfig()

    @Volatile
    private var encoderInputName: String = "input_features"
    @Volatile
    private var decoderInputNames: Set<String> = emptySet()
    @Volatile
    private var decoderOutputNames: List<String> = emptyList()
    @Volatile
    private var isLoadedInternal: Boolean = false

    val isLoaded: Boolean get() = isLoadedInternal

    init {
        modelManager.setOnModelInvalidatedListener {
            release()
        }
    }

    /**
     * Loads the encoder, merged decoder, tokenizer, and config into memory on a background thread.
     * Safe to call repeatedly; returns Result.success if already loaded.
     */
    suspend fun ensureLoaded(): Result<Unit> = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (isLoadedInternal && encoderSession != null && decoderSession != null && tokenizer != null) {
                return@withLock Result.success(Unit)
            }
            val files = modelManager.getModelFiles()
                ?: return@withLock Result.failure(
                    IllegalStateException("Whisper Kur’an modeli henüz indirilmemiş.")
                )

            runCatching {
                val parsedConfig = parseConfig(files.configFile.readText(Charsets.UTF_8))
                val loadedTokenizer = WhisperBpeTokenizer.fromFile(files.tokenizerFile)
                val env = OrtEnvironment.getEnvironment()

                val opts = OrtSession.SessionOptions().apply {
                    val cores = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
                    setIntraOpNumThreads(cores)
                    setInterOpNumThreads(1)
                    setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT)
                }

                val encSession = try {
                    env.createSession(files.encoderFile.absolutePath, opts)
                } catch (e: Exception) {
                    opts.close()
                    throw IllegalStateException("Ses kodlayıcı (encoder) yüklenemedi: ${e.message}", e)
                }

                val decSession = try {
                    env.createSession(files.decoderFile.absolutePath, opts)
                } catch (e: Exception) {
                    runCatching { encSession.close() }
                    opts.close()
                    throw IllegalStateException("Arapça çözücü (decoder) yüklenemedi: ${e.message}", e)
                }
                opts.close()

                val encInput = encSession.inputNames.firstOrNull() ?: "input_features"
                val decInputs = decSession.inputNames.toSet()
                val decOutputs = decSession.outputNames.toList()

                ortEnv = env
                encoderSession = encSession
                decoderSession = decSession
                tokenizer = loadedTokenizer
                config = parsedConfig
                encoderInputName = encInput
                decoderInputNames = decInputs
                decoderOutputNames = decOutputs
                isLoadedInternal = true
            }.onFailure {
                releaseInternal()
            }
        }
    }

    /**
     * Transcribes 16 kHz mono 16-bit little-endian PCM bytes into vocalized Quranic Arabic text.
     * Applies DSP preprocessing (high-pass filter, soft noise gate, RMS AGC) and optional
     * verified-prior-words context conditioning via <|startofprev|>.
     */
    suspend fun transcribePcm16(
        pcmBytes: ByteArray,
        maxNewTokens: Int = 96,
        previousContextArabic: String? = null
    ): Result<WhisperTranscriptionResult> = withContext(Dispatchers.Default) {
        if (pcmBytes.size < 6400) { // < 0.2s
            return@withContext Result.success(WhisperTranscriptionResult("", 0L, 0))
        }
        val loadRes = ensureLoaded()
        if (loadRes.isFailure) {
            return@withContext Result.failure(
                loadRes.exceptionOrNull() ?: IllegalStateException("Model yüklenemedi.")
            )
        }

        val startMs = System.currentTimeMillis()
        val rawSamples = WhisperMelSpectrogramExtractor.pcm16LeToFloatArray(pcmBytes)
        val cleanedSamples = AudioPreprocessor.process(rawSamples)
        val audioDurationSec = (cleanedSamples.size.toFloat() / WhisperMelSpectrogramExtractor.SAMPLE_RATE.toFloat())
        val dynamicCap = (audioDurationSec * 26f).toInt().coerceIn(24, maxNewTokens)

        currentCoroutineContext().ensureActive()
        val melFeatures = WhisperMelSpectrogramExtractor.extractLogMelFeatures(cleanedSamples)

        currentCoroutineContext().ensureActive()
        mutex.withLock {
            val env = ortEnv ?: return@withLock Result.failure(IllegalStateException("ONNX ortamı hazır değil."))
            val enc = encoderSession ?: return@withLock Result.failure(IllegalStateException("Kodlayıcı hazır değil."))
            val dec = decoderSession ?: return@withLock Result.failure(IllegalStateException("Çözücü hazır değil."))
            val tok = tokenizer ?: return@withLock Result.failure(IllegalStateException("Sözlük hazır değil."))

            runCatching {
                val melShape = longArrayOf(
                    1L,
                    WhisperMelSpectrogramExtractor.N_MELS.toLong(),
                    WhisperMelSpectrogramExtractor.N_FRAMES.toLong()
                )
                val melTensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(melFeatures), melShape)
                var encResult: OrtSession.Result? = null
                try {
                    encResult = enc.run(mapOf(encoderInputName to melTensor))
                    val encoderHiddenStates = encResult[0] as OnnxTensor

                    val decodeOut = runGreedyMergedDecoder(
                        env = env,
                        decoder = dec,
                        encoderHiddenStates = encoderHiddenStates,
                        tokenizer = tok,
                        maxNewTokens = dynamicCap,
                        previousContextArabic = previousContextArabic
                    )

                    val filtered = decodeOut.filteredAsSilence
                    val arabicText = if (filtered) "" else tok.decode(decodeOut.tokenIds)
                    val latency = System.currentTimeMillis() - startMs
                    WhisperTranscriptionResult(
                        textArabic = arabicText,
                        latencyMs = latency,
                        tokenCount = if (filtered) 0 else decodeOut.tokenIds.size,
                        avgLogProb = decodeOut.avgLogProb,
                        noSpeechProb = decodeOut.noSpeechProb,
                        filteredAsSilence = filtered
                    )
                } finally {
                    runCatching { encResult?.close() }
                    runCatching { melTensor.close() }
                }
            }
        }
    }

    private data class DecodeOutput(
        val tokenIds: List<Int>,
        val avgLogProb: Float,
        val noSpeechProb: Float,
        val filteredAsSilence: Boolean
    )

    private data class TokenStepChoice(
        val tokenId: Int,
        val rawTopTokenId: Int,
        val logProb: Float,
        val noSpeechProb: Float
    )

    private suspend fun runGreedyMergedDecoder(
        env: OrtEnvironment,
        decoder: OrtSession,
        encoderHiddenStates: OnnxTensor,
        tokenizer: WhisperBpeTokenizer,
        maxNewTokens: Int,
        previousContextArabic: String?
    ): DecodeOutput {
        val prompt = tokenizer.promptTokenIdsArabicWithContext(previousContextArabic)
        val generated = mutableListOf<Int>()

        val decoderPastNames = decoderInputNames.filter { it.startsWith("past_key_values.") && it.contains(".decoder.") }.sorted()
        val encoderPastNames = decoderInputNames.filter { it.startsWith("past_key_values.") && it.contains(".encoder.") }.sorted()
        val hasUseCacheBranch = "use_cache_branch" in decoderInputNames
        val hasEncoderHiddenStates = "encoder_hidden_states" in decoderInputNames

        val emptyPastTensors = mutableListOf<OnnxTensor>()
        val cachedEncoderTensors = mutableMapOf<String, OnnxTensor>()
        var currentDecoderPastTensors = mutableMapOf<String, OnnxTensor>()
        var firstStepResult: OrtSession.Result? = null
        var activeStepResult: OrtSession.Result? = null

        var firstNoSpeechProb = 0f
        var logProbSum = 0.0
        var logProbCount = 0
        var hitNoSpeechStart = false

        try {
            val emptyShape = longArrayOf(1L, config.decoderAttentionHeads.toLong(), 0L, config.headDim.toLong())
            val emptyBuffer = FloatBuffer.allocate(0)

            var inputIdsArray = prompt
            var step = 0

            while (step < maxNewTokens) {
                currentCoroutineContext().ensureActive()
                val useCache = step > 0
                val feeds = LinkedHashMap<String, OnnxTensor>(decoderInputNames.size)

                val inputIdsTensor = OnnxTensor.createTensor(
                    env,
                    LongBuffer.wrap(inputIdsArray),
                    longArrayOf(1L, inputIdsArray.size.toLong())
                )
                feeds["input_ids"] = inputIdsTensor

                if (hasEncoderHiddenStates) {
                    feeds["encoder_hidden_states"] = encoderHiddenStates
                }

                var useCacheTensor: OnnxTensor? = null
                if (hasUseCacheBranch) {
                    useCacheTensor = OnnxTensor.createTensor(env, booleanArrayOf(useCache))
                    feeds["use_cache_branch"] = useCacheTensor
                }

                if (!useCache) {
                    for (name in decoderPastNames) {
                        val t = OnnxTensor.createTensor(env, emptyBuffer, emptyShape)
                        emptyPastTensors.add(t)
                        feeds[name] = t
                    }
                    for (name in encoderPastNames) {
                        val t = OnnxTensor.createTensor(env, emptyBuffer, emptyShape)
                        emptyPastTensors.add(t)
                        feeds[name] = t
                    }
                } else {
                    for ((k, v) in currentDecoderPastTensors) {
                        feeds[k] = v
                    }
                    for ((k, v) in cachedEncoderTensors) {
                        feeds[k] = v
                    }
                }

                val stepResult = try {
                    decoder.run(feeds)
                } finally {
                    runCatching { inputIdsTensor.close() }
                    runCatching { useCacheTensor?.close() }
                }

                // Extract greedy argmax and confidence statistics from last sequence position of logits
                val logitsTensor = stepResult[0] as OnnxTensor
                val choice = selectTokenWithConfidence(logitsTensor, tokenizer, computeNoSpeech = step == 0)
                val nextTokenId = choice.tokenId

                if (step == 0) {
                    firstNoSpeechProb = choice.noSpeechProb
                    if (choice.rawTopTokenId == tokenizer.noSpeechTokenId && firstNoSpeechProb > 0.55f) {
                        hitNoSpeechStart = true
                    }
                }

                // Release old intermediate decoder result (keep step 0 result alive for encoder KV cache!)
                if (step == 0) {
                    firstStepResult = stepResult
                    for (pastName in encoderPastNames) {
                        val presentName = pastName.replaceFirst("past_key_values.", "present.")
                        val outIdx = decoderOutputNames.indexOf(presentName)
                        if (outIdx >= 0) {
                            cachedEncoderTensors[pastName] = stepResult[outIdx] as OnnxTensor
                        }
                    }
                } else {
                    runCatching { activeStepResult?.close() }
                    activeStepResult = stepResult
                }

                // Refresh decoder self-attention KV cache for next token
                val nextDecoderPast = mutableMapOf<String, OnnxTensor>()
                for (pastName in decoderPastNames) {
                    val presentName = pastName.replaceFirst("past_key_values.", "present.")
                    val outIdx = decoderOutputNames.indexOf(presentName)
                    if (outIdx >= 0) {
                        nextDecoderPast[pastName] = stepResult[outIdx] as OnnxTensor
                    }
                }
                currentDecoderPastTensors = nextDecoderPast

                if (hitNoSpeechStart) {
                    break
                }
                if (nextTokenId == config.eosTokenId || nextTokenId == tokenizer.endOfTextId) {
                    break
                }
                generated.add(nextTokenId)
                logProbSum += choice.logProb.toDouble()
                logProbCount++

                // Anti-hallucination repetition guard
                if (isRepetitionLoop(generated)) {
                    break
                }

                inputIdsArray = longArrayOf(nextTokenId.toLong())
                step++
            }
        } finally {
            runCatching { activeStepResult?.close() }
            runCatching { firstStepResult?.close() }
            emptyPastTensors.forEach { runCatching { it.close() } }
        }

        val avgLogProb = if (logProbCount > 0) (logProbSum / logProbCount).toFloat() else 0f
        val lowConfidenceHallucination = hitNoSpeechStart ||
            (firstNoSpeechProb > 0.65f && avgLogProb < -0.90f) ||
            (logProbCount >= 2 && avgLogProb < -1.55f)

        return DecodeOutput(
            tokenIds = generated,
            avgLogProb = avgLogProb,
            noSpeechProb = firstNoSpeechProb,
            filteredAsSilence = lowConfidenceHallucination
        )
    }

    private fun selectTokenWithConfidence(
        logitsTensor: OnnxTensor,
        tokenizer: WhisperBpeTokenizer,
        computeNoSpeech: Boolean
    ): TokenStepChoice {
        val shape = logitsTensor.info.shape
        val seqLen = if (shape.size >= 3) shape[1].toInt() else 1
        val vocabSize = if (shape.size >= 3) shape[2].toInt() else shape.last().toInt()
        val buf = logitsTensor.floatBuffer
        val offset = (seqLen - 1).coerceAtLeast(0) * vocabSize

        var bestId = tokenizer.endOfTextId
        var bestVal = Float.NEGATIVE_INFINITY
        var rawTopId = tokenizer.endOfTextId
        var rawMaxVal = Float.NEGATIVE_INFINITY
        val limit = min(vocabSize, buf.limit() - offset)

        for (i in 0 until limit) {
            val v = buf.get(offset + i)
            if (v > rawMaxVal) {
                rawMaxVal = v
                rawTopId = i
            }
            // Suppress non-lexical timestamp/language/nospeech tokens except EOS
            if (i != tokenizer.endOfTextId && i != config.eosTokenId && tokenizer.isSpecialOrTimestamp(i)) {
                continue
            }
            if (v > bestVal) {
                bestVal = v
                bestId = i
            }
        }

        var sumExp = 0.0
        for (i in 0 until limit) {
            sumExp += kotlin.math.exp((buf.get(offset + i) - rawMaxVal).toDouble())
        }
        val logDenom = rawMaxVal.toDouble() + kotlin.math.ln(sumExp.coerceAtLeast(1e-12))
        val bestLogProb = (bestVal.toDouble() - logDenom).toFloat()
        val noSpeechProb = if (computeNoSpeech && tokenizer.noSpeechTokenId in 0 until limit) {
            val nsLogit = buf.get(offset + tokenizer.noSpeechTokenId).toDouble()
            kotlin.math.exp(nsLogit - logDenom).toFloat().coerceIn(0f, 1f)
        } else 0f

        return TokenStepChoice(
            tokenId = bestId,
            rawTopTokenId = rawTopId,
            logProb = bestLogProb,
            noSpeechProb = noSpeechProb
        )
    }

    private fun isRepetitionLoop(tokens: List<Int>): Boolean {
        val n = tokens.size
        if (n >= 4 && tokens[n - 1] == tokens[n - 2] && tokens[n - 2] == tokens[n - 3] && tokens[n - 3] == tokens[n - 4]) {
            return true
        }
        if (n >= 8 &&
            tokens[n - 1] == tokens[n - 3] && tokens[n - 3] == tokens[n - 5] && tokens[n - 5] == tokens[n - 7] &&
            tokens[n - 2] == tokens[n - 4] && tokens[n - 4] == tokens[n - 6] && tokens[n - 6] == tokens[n - 8]
        ) {
            return true
        }
        if (n >= 9) {
            val a = tokens.subList(n - 3, n)
            val b = tokens.subList(n - 6, n - 3)
            val c = tokens.subList(n - 9, n - 6)
            if (a == b && b == c) return true
        }
        return false
    }

    private fun parseConfig(rawJson: String): WhisperConfig {
        return runCatching {
            val obj = JSONObject(rawJson)
            val layers = obj.optInt("decoder_layers", 6).coerceAtLeast(1)
            val heads = obj.optInt("decoder_attention_heads", 8).coerceAtLeast(1)
            val dModel = obj.optInt("d_model", 512).coerceAtLeast(heads)
            val vocab = obj.optInt("vocab_size", 51865)
            val eos = obj.optInt("eos_token_id", 50257)
            WhisperConfig(
                numDecoderLayers = layers,
                decoderAttentionHeads = heads,
                dModel = dModel,
                headDim = dModel / heads,
                vocabSize = vocab,
                eosTokenId = eos
            )
        }.getOrDefault(WhisperConfig())
    }

    fun release() {
        releaseInternal()
    }

    private fun releaseInternal() {
        isLoadedInternal = false
        runCatching { decoderSession?.close() }
        runCatching { encoderSession?.close() }
        decoderSession = null
        encoderSession = null
        tokenizer = null
        ortEnv = null
    }
}
