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
import java.nio.FloatBuffer
import java.nio.LongBuffer

data class FastConformerTranscriptionResult(
    val textArabic: String,
    val meanConfidence: Float,
    val minTokenConfidence: Float,
    val wordConfidences: List<DecodedWordConfidence>,
    val latencyMs: Long,
    val frameCount: Int
)

/**
 * On-device NVIDIA FastConformer CTC engine running the CC-BY-4.0 Tilawi Quran model
 * (muhdur/tilawi-fastconformer-quran) via Microsoft ONNX Runtime.
 * - Preprocessor is embedded inside the ONNX graph (takes raw 16 kHz mono float32 PCM).
 * - Applies AudioPreprocessor (DC removal, 80 Hz HPF, soft gate, RMS AGC) before inference.
 * - Dynamically resolves input/output tensor names for broad ONNX export compatibility.
 */
class FastConformerOnnxEngine(
    private val modelManager: FastConformerModelManager
) {
    private val mutex = Mutex()

    @Volatile
    private var ortEnv: OrtEnvironment? = null
    @Volatile
    private var session: OrtSession? = null
    @Volatile
    private var decoder: FastConformerCtcDecoder? = null
    @Volatile
    private var audioInputName: String = "audio_signal"
    @Volatile
    private var lengthInputName: String? = "length"
    @Volatile
    private var isLoadedInternal: Boolean = false

    val isLoaded: Boolean get() = isLoadedInternal

    init {
        modelManager.setOnModelInvalidatedListener {
            release()
        }
    }

    suspend fun ensureLoaded(): Result<Unit> = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (isLoadedInternal && session != null && decoder != null) {
                return@withLock Result.success(Unit)
            }
            val files = modelManager.getModelFiles()
                ?: return@withLock Result.failure(
                    IllegalStateException("Tilawi FastConformer modeli henüz indirilmemiş.")
                )

            runCatching {
                val loadedDecoder = FastConformerCtcDecoder.fromFile(files.vocabFile)
                val env = OrtEnvironment.getEnvironment()
                val opts = OrtSession.SessionOptions().apply {
                    val cores = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
                    setIntraOpNumThreads(cores)
                    setInterOpNumThreads(1)
                    setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT)
                }

                val ortSession = try {
                    env.createSession(files.modelFile.absolutePath, opts)
                } finally {
                    opts.close()
                }

                val inputs = ortSession.inputNames.toList()
                val resolvedAudioInput = inputs.firstOrNull {
                    it.contains("audio", ignoreCase = true) || it.contains("signal", ignoreCase = true)
                } ?: inputs.firstOrNull() ?: "audio_signal"

                val resolvedLengthInput = inputs.firstOrNull {
                    it != resolvedAudioInput && (it.contains("len", ignoreCase = true) || it.contains("size", ignoreCase = true))
                } ?: inputs.firstOrNull { it != resolvedAudioInput }

                ortEnv = env
                session = ortSession
                decoder = loadedDecoder
                audioInputName = resolvedAudioInput
                lengthInputName = resolvedLengthInput
                isLoadedInternal = true
            }.onFailure {
                releaseInternal()
            }
        }
    }

    suspend fun transcribePcm16(
        pcmBytes: ByteArray
    ): Result<FastConformerTranscriptionResult> = withContext(Dispatchers.Default) {
        if (pcmBytes.size < 6400) { // < 0.2s
            return@withContext Result.success(
                FastConformerTranscriptionResult("", 0f, 0f, emptyList(), 0L, 0)
            )
        }

        val loadRes = ensureLoaded()
        if (loadRes.isFailure) {
            return@withContext Result.failure(
                loadRes.exceptionOrNull() ?: IllegalStateException("FastConformer yüklenemedi.")
            )
        }

        val startMs = System.currentTimeMillis()
        val rawSamples = WhisperMelSpectrogramExtractor.pcm16LeToFloatArray(pcmBytes)
        val cleanedSamples = AudioPreprocessor.process(rawSamples)
        currentCoroutineContext().ensureActive()

        mutex.withLock {
            val env = ortEnv ?: return@withLock Result.failure(IllegalStateException("ONNX ortamı hazır değil."))
            val ortSession = session ?: return@withLock Result.failure(IllegalStateException("FastConformer oturumu hazır değil."))
            val ctcDecoder = decoder ?: return@withLock Result.failure(IllegalStateException("CTC sözlüğü hazır değil."))

            runCatching {
                val sampleCount = cleanedSamples.size.toLong()
                val audioTensor = OnnxTensor.createTensor(
                    env,
                    FloatBuffer.wrap(cleanedSamples),
                    longArrayOf(1L, sampleCount)
                )
                val lengthTensor = lengthInputName?.let {
                    OnnxTensor.createTensor(
                        env,
                        LongBuffer.wrap(longArrayOf(sampleCount)),
                        longArrayOf(1L)
                    )
                }

                var ortResult: OrtSession.Result? = null
                try {
                    val feeds = LinkedHashMap<String, OnnxTensor>(2)
                    feeds[audioInputName] = audioTensor
                    if (lengthInputName != null && lengthTensor != null) {
                        feeds[lengthInputName!!] = lengthTensor
                    }

                    ortResult = ortSession.run(feeds)
                    val outTensor = ortResult[0] as OnnxTensor
                    val shape = outTensor.info.shape
                    val numFrames = when {
                        shape.size >= 3 -> shape[1].toInt()
                        shape.size == 2 -> shape[0].toInt()
                        else -> 0
                    }
                    val vocabSize = when {
                        shape.size >= 3 -> shape[2].toInt()
                        shape.size == 2 -> shape[1].toInt()
                        else -> 0
                    }
                    val buf = outTensor.floatBuffer
                    val flat = FloatArray(buf.remaining())
                    buf.get(flat)

                    val decoded = ctcDecoder.decodeGreedyWithConfidence(
                        scores = flat,
                        numFrames = numFrames,
                        vocabSize = vocabSize
                    )
                    FastConformerTranscriptionResult(
                        textArabic = decoded.textArabic,
                        meanConfidence = decoded.meanConfidence,
                        minTokenConfidence = decoded.minTokenConfidence,
                        wordConfidences = decoded.wordConfidences,
                        latencyMs = System.currentTimeMillis() - startMs,
                        frameCount = numFrames
                    )
                } finally {
                    runCatching { ortResult?.close() }
                    runCatching { lengthTensor?.close() }
                    runCatching { audioTensor.close() }
                }
            }
        }
    }

    fun release() {
        releaseInternal()
    }

    private fun releaseInternal() {
        isLoadedInternal = false
        runCatching { session?.close() }
        session = null
        decoder = null
        ortEnv = null
    }
}
