package com.example.data.engine

import android.content.Context
import android.os.StatFs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.concurrent.TimeUnit

data class WhisperModelFiles(
    val encoderFile: File,
    val decoderFile: File,
    val tokenizerFile: File,
    val configFile: File,
    val generationConfigFile: File
) {
    val totalSizeBytes: Long
        get() = listOf(encoderFile, decoderFile, tokenizerFile, configFile, generationConfigFile)
            .filter { it.exists() }
            .sumOf { it.length() }
}

sealed class WhisperModelState {
    data object Checking : WhisperModelState()
    data class NotDownloaded(val estimatedSizeMb: Int = 106) : WhisperModelState()
    data class Downloading(
        val downloadedBytes: Long,
        val totalBytes: Long,
        val currentFileLabelTr: String,
        val fileIndex: Int,
        val fileCount: Int
    ) : WhisperModelState() {
        val progressFraction: Float
            get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    }
    data class Ready(val totalSizeBytes: Long) : WhisperModelState() {
        val totalSizeMb: Int get() = (totalSizeBytes / (1024L * 1024L)).toInt().coerceAtLeast(1)
    }
    data class Error(val messageTr: String, val isDiskSpaceError: Boolean = false) : WhisperModelState()
}

data class WhisperModelFileSpec(
    val remotePath: String,
    val localFileName: String,
    val labelTr: String,
    val estimatedBytes: Long,
    val minValidBytes: Long
)

/**
 * Manages the one-time download, integrity validation, resume support, and removal
 * of the quantized Apache-2.0 tarteel-ai/whisper-base-ar-quran ONNX neural network files.
 * Model files are pure inert weights/JSON (never executable code) stored privately in filesDir.
 */
class WhisperModelManager(
    context: Context,
    private val baseUrl: String = DEFAULT_MODEL_BASE_URL
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val modelClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val modelDir: File by lazy {
        File(appContext.filesDir, "models/whisper-base-ar-quran").apply { mkdirs() }
    }

    private val _state = MutableStateFlow<WhisperModelState>(WhisperModelState.Checking)
    val state: StateFlow<WhisperModelState> = _state.asStateFlow()

    private var downloadJob: Job? = null
    private var onModelDeletedOrChanged: (() -> Unit)? = null

    init {
        refreshStatus()
        scope.launch {
            runCatching {
                val legacyDir = File(appContext.filesDir, "models/tilawi-fastconformer-quran")
                if (legacyDir.exists()) {
                    legacyDir.deleteRecursively()
                }
            }
        }
    }

    fun setOnModelInvalidatedListener(listener: () -> Unit) {
        onModelDeletedOrChanged = listener
    }

    fun getModelFiles(): WhisperModelFiles? {
        val files = WhisperModelFiles(
            encoderFile = File(modelDir, "encoder_model_quantized.onnx"),
            decoderFile = File(modelDir, "decoder_model_merged_quantized.onnx"),
            tokenizerFile = File(modelDir, "tokenizer.json"),
            configFile = File(modelDir, "config.json"),
            generationConfigFile = File(modelDir, "generation_config.json")
        )
        return if (areFilesValid(files)) files else null
    }

    fun refreshStatus() {
        if (downloadJob?.isActive == true) return
        val files = getModelFiles()
        _state.value = if (files != null) {
            WhisperModelState.Ready(totalSizeBytes = files.totalSizeBytes)
        } else {
            WhisperModelState.NotDownloaded(estimatedSizeMb = TOTAL_ESTIMATED_MB)
        }
    }

    fun downloadModel() {
        if (downloadJob?.isActive == true) return

        downloadJob = scope.launch {
            try {
                // Pre-flight disk space check (require ~180 MB free for safe temp + rename)
                val freeBytes = runCatching {
                    val stat = StatFs(appContext.filesDir.absolutePath)
                    stat.availableBytes
                }.getOrDefault(Long.MAX_VALUE)

                val minRequiredBytes = 180L * 1024L * 1024L
                if (freeBytes < minRequiredBytes) {
                    val freeMb = freeBytes / (1024L * 1024L)
                    _state.value = WhisperModelState.Error(
                        messageTr = "Yetersiz depolama alanı (${freeMb} MB boş). Model için en az 180 MB boş alan gerekiyor.",
                        isDiskSpaceError = true
                    )
                    return@launch
                }

                modelDir.mkdirs()
                val totalEstimatedBytes = MODEL_FILE_SPECS.sumOf { it.estimatedBytes }
                val knownSizes = MODEL_FILE_SPECS.associate { it.localFileName to it.estimatedBytes }.toMutableMap()
                val completedBytesMap = MODEL_FILE_SPECS.associate { spec ->
                    val existing = File(modelDir, spec.localFileName)
                    val validSize = if (existing.exists() && existing.length() >= spec.minValidBytes) existing.length() else 0L
                    spec.localFileName to validSize
                }.toMutableMap()

                MODEL_FILE_SPECS.forEachIndexed { index, spec ->
                    val targetFile = File(modelDir, spec.localFileName)
                    if (targetFile.exists() && targetFile.length() >= spec.minValidBytes && isBasicFileContentValid(targetFile, spec)) {
                        completedBytesMap[spec.localFileName] = targetFile.length()
                        knownSizes[spec.localFileName] = targetFile.length()
                        return@forEachIndexed
                    }

                    val partFile = File(modelDir, "${spec.localFileName}.part")
                    var existingPartBytes = if (partFile.exists()) partFile.length() else 0L
                    val url = "${baseUrl.trimEnd('/')}/${spec.remotePath}"

                    val reqBuilder = Request.Builder()
                        .url(url)
                        .header("User-Agent", "MurshidAI-Android/1.0")
                    if (existingPartBytes > 0L) {
                        reqBuilder.header("Range", "bytes=$existingPartBytes-")
                    }

                    modelClient.newCall(reqBuilder.build()).execute().use { response ->
                        val isResumed = response.code == 206
                        if (!response.isSuccessful && response.code != 206) {
                            throw IllegalStateException("Sunucu hatası (HTTP ${response.code}): ${spec.labelTr}")
                        }

                        if (existingPartBytes > 0L && !isResumed) {
                            // Server ignored Range header; restart clean
                            partFile.delete()
                            existingPartBytes = 0L
                        }

                        val body = response.body ?: throw IllegalStateException("Boş indirme yanıtı: ${spec.labelTr}")
                        val contentLen = body.contentLength()
                        if (contentLen > 0L) {
                            knownSizes[spec.localFileName] = existingPartBytes + contentLen
                        }

                        val output = if (isResumed) {
                            RandomAccessFile(partFile, "rw").apply { seek(existingPartBytes) }
                        } else {
                            null
                        }
                        val streamOut = if (!isResumed) FileOutputStream(partFile, false) else null

                        var writtenForFile = existingPartBytes
                        var lastUiEmitMs = 0L
                        try {
                            body.byteStream().use { input ->
                                val buffer = ByteArray(32 * 1024)
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read == -1) break
                                    if (output != null) {
                                        output.write(buffer, 0, read)
                                    } else {
                                        streamOut?.write(buffer, 0, read)
                                    }
                                    writtenForFile += read
                                    completedBytesMap[spec.localFileName] = writtenForFile

                                    val now = System.currentTimeMillis()
                                    if (now - lastUiEmitMs >= 120L) {
                                        lastUiEmitMs = now
                                        val aggregateDone = completedBytesMap.values.sum()
                                        val aggregateTotal = maxOf(knownSizes.values.sum(), totalEstimatedBytes, aggregateDone)
                                        _state.value = WhisperModelState.Downloading(
                                            downloadedBytes = aggregateDone,
                                            totalBytes = aggregateTotal,
                                            currentFileLabelTr = spec.labelTr,
                                            fileIndex = index + 1,
                                            fileCount = MODEL_FILE_SPECS.size
                                        )
                                    }
                                }
                            }
                        } finally {
                            runCatching { output?.close() }
                            runCatching { streamOut?.flush() }
                            runCatching { streamOut?.close() }
                        }
                    }

                    if (partFile.length() < spec.minValidBytes || !isBasicFileContentValid(partFile, spec)) {
                        partFile.delete()
                        throw IllegalStateException("İndirilen dosya doğrulanamadı: ${spec.labelTr}. Lütfen tekrar deneyin.")
                    }

                    if (targetFile.exists()) targetFile.delete()
                    if (!partFile.renameTo(targetFile)) {
                        partFile.copyTo(targetFile, overwrite = true)
                        partFile.delete()
                    }
                    completedBytesMap[spec.localFileName] = targetFile.length()
                    knownSizes[spec.localFileName] = targetFile.length()
                }

                val readyFiles = getModelFiles()
                    ?: throw IllegalStateException("Model dosyaları eksik veya bozuk. Lütfen tekrar indirin.")

                _state.value = WhisperModelState.Ready(totalSizeBytes = readyFiles.totalSizeBytes)
            } catch (e: CancellationException) {
                refreshStatus()
                throw e
            } catch (e: Exception) {
                val msg = when {
                    e.message?.contains("Unable to resolve host", ignoreCase = true) == true ->
                        "İnternet bağlantısı kurulamadı. Bağlantınızı kontrol edip tekrar deneyin."
                    e.message?.contains("timeout", ignoreCase = true) == true ->
                        "İndirme zaman aşımına uğradı. Daha kararlı bir bağlantıda tekrar deneyin."
                    else -> e.message ?: "Model indirilirken beklenmeyen bir hata oluştu."
                }
                _state.value = WhisperModelState.Error(messageTr = msg)
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        refreshStatus()
    }

    fun deleteModel() {
        downloadJob?.cancel()
        downloadJob = null
        onModelDeletedOrChanged?.invoke()
        runCatching {
            modelDir.listFiles()?.forEach { it.delete() }
        }
        _state.value = WhisperModelState.NotDownloaded(estimatedSizeMb = TOTAL_ESTIMATED_MB)
    }

    private fun areFilesValid(files: WhisperModelFiles): Boolean {
        val pairs = listOf(
            files.encoderFile to MODEL_FILE_SPECS[0],
            files.decoderFile to MODEL_FILE_SPECS[1],
            files.tokenizerFile to MODEL_FILE_SPECS[2],
            files.configFile to MODEL_FILE_SPECS[3],
            files.generationConfigFile to MODEL_FILE_SPECS[4]
        )
        return pairs.all { (file, spec) ->
            file.exists() && file.length() >= spec.minValidBytes && isBasicFileContentValid(file, spec)
        }
    }

    private fun isBasicFileContentValid(file: File, spec: WhisperModelFileSpec): Boolean {
        if (!file.exists() || file.length() < spec.minValidBytes) return false
        return if (spec.localFileName.endsWith(".json")) {
            val head = runCatching {
                file.inputStream().use { inp ->
                    val buf = ByteArray(16)
                    val n = inp.read(buf)
                    if (n > 0) String(buf, 0, n).trimStart() else ""
                }
            }.getOrDefault("")
            head.startsWith("{")
        } else {
            true
        }
    }

    companion object {
        const val MODEL_DISPLAY_NAME_TR = "Whisper Base Kur’an (ONNX INT8)"
        const val MODEL_ATTRIBUTION_TR = "tarteel-ai/whisper-base-ar-quran (Apache-2.0)"
        const val DEFAULT_MODEL_BASE_URL = "https://huggingface.co/Mustanad/whisper-base-ar-quran-onnx/resolve/main"
        const val TOTAL_ESTIMATED_MB = 106

        val MODEL_FILE_SPECS = listOf(
            WhisperModelFileSpec(
                remotePath = "onnx/encoder_model_quantized.onnx",
                localFileName = "encoder_model_quantized.onnx",
                labelTr = "Ses Kodlayıcı (Encoder)",
                estimatedBytes = 23_500_000L,
                minValidBytes = 10_000_000L
            ),
            WhisperModelFileSpec(
                remotePath = "onnx/decoder_model_merged_quantized.onnx",
                localFileName = "decoder_model_merged_quantized.onnx",
                labelTr = "Arapça Çözücü (Decoder)",
                estimatedBytes = 79_500_000L,
                minValidBytes = 35_000_000L
            ),
            WhisperModelFileSpec(
                remotePath = "tokenizer.json",
                localFileName = "tokenizer.json",
                labelTr = "Kur’an Sözlüğü (Tokenizer)",
                estimatedBytes = 2_400_000L,
                minValidBytes = 500_000L
            ),
            WhisperModelFileSpec(
                remotePath = "config.json",
                localFileName = "config.json",
                labelTr = "Model Yapılandırması",
                estimatedBytes = 2_000L,
                minValidBytes = 200L
            ),
            WhisperModelFileSpec(
                remotePath = "generation_config.json",
                localFileName = "generation_config.json",
                labelTr = "Üretim Ayarları",
                estimatedBytes = 4_000L,
                minValidBytes = 100L
            )
        )
    }
}
