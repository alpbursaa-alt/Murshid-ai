package com.example.data.engine

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import com.example.domain.model.AudioSegment
import com.example.domain.model.RecitationCaptureMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.log10
import kotlin.math.sqrt

data class StreamingTelemetry(
    val decibels: Float = 0f,
    val normalizedLevel: Float = 0f,
    val recentLevels: List<Float> = List(28) { 0.06f },
    val elapsedSeconds: Int = 0
)

sealed class StreamingRecorderState {
    data object Idle : StreamingRecorderState()
    data object Recording : StreamingRecorderState()
    data object Paused : StreamingRecorderState()
    data class Error(val messageTr: String) : StreamingRecorderState()
}

/**
 * Foreground-only AudioRecord capturer supporting:
 * 1) AYAH_BY_AYAH: Records a complete ayah without mid-word slicing; emits on explicit finish.
 * 2) CONTINUOUS_VAD: Uses pause/silence detection (VadSegmentDecider) to slice cleanly at waqf pauses.
 */
class AndroidStreamingAudioRecorder(
    private val context: Context,
    private val sampleRateHz: Int = 16_000,
    private val maxAyahDurationMs: Long = 90_000L
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow<StreamingRecorderState>(StreamingRecorderState.Idle)
    val state: StateFlow<StreamingRecorderState> = _state.asStateFlow()

    private val _telemetry = MutableStateFlow(StreamingTelemetry())
    val telemetry: StateFlow<StreamingTelemetry> = _telemetry.asStateFlow()

    private val _segments = MutableSharedFlow<AudioSegment>(
        replay = 0,
        extraBufferCapacity = 8,
        onBufferOverflow = BufferOverflow.SUSPEND
    )
    val segments: SharedFlow<AudioSegment> = _segments.asSharedFlow()

    private val _partialSnapshots = MutableSharedFlow<AudioSegment>(
        replay = 0,
        extraBufferCapacity = 2,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val partialSnapshots: SharedFlow<AudioSegment> = _partialSnapshots.asSharedFlow()

    private var recordJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private val isPaused = AtomicBoolean(false)
    private val isRunning = AtomicBoolean(false)
    private val emitOnStop = AtomicBoolean(false)
    private val activeTargetAyah = AtomicInteger(-1)

    @Volatile
    private var currentMode: RecitationCaptureMode = RecitationCaptureMode.AYAH_BY_AYAH
    private var elapsedMs: Long = 0L
    private var segmentIndex: Int = 0

    fun hasMicrophonePermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

    fun start(
        mode: RecitationCaptureMode = RecitationCaptureMode.AYAH_BY_AYAH,
        targetAyahNumber: Int? = null
    ): Boolean {
        if (!hasMicrophonePermission()) {
            _state.value = StreamingRecorderState.Error(
                "Mikrofon izni verilmedi. Lütfen mikrofon erişimine izin verin."
            )
            return false
        }
        if (isRunning.get()) {
            if (isPaused.get()) resume()
            return true
        }

        currentMode = mode
        emitOnStop.set(false)
        activeTargetAyah.set(targetAyahNumber ?: -1)

        val channelConfig = AudioFormat.CHANNEL_IN_MONO
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        val minBuf = AudioRecord.getMinBufferSize(sampleRateHz, channelConfig, encoding)
        if (minBuf <= 0) {
            _state.value = StreamingRecorderState.Error(
                "Cihaz mikrofon donanımı uygun ses örnekleme hızında başlatılamadı."
            )
            return false
        }

        val bufferSize = maxOf(minBuf * 2, sampleRateHz * 2 / 4)
        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                sampleRateHz,
                channelConfig,
                encoding,
                bufferSize
            )
        } catch (e: SecurityException) {
            _state.value = StreamingRecorderState.Error(
                "Güvenlik nedeniyle mikrofona erişilemedi. İzin ayarlarını kontrol edin."
            )
            return false
        } catch (e: Exception) {
            _state.value = StreamingRecorderState.Error(
                "Mikrofon başlatılırken beklenmeyen bir hata oluştu."
            )
            return false
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { recorder.release() }
            _state.value = StreamingRecorderState.Error(
                "Mikrofon başka bir uygulama tarafından kullanılıyor olabilir."
            )
            return false
        }

        audioRecord = recorder
        isPaused.set(false)
        isRunning.set(true)
        elapsedMs = 0L
        segmentIndex = 0
        _telemetry.value = StreamingTelemetry()

        try {
            recorder.startRecording()
        } catch (e: Exception) {
            cleanupRecorder()
            _state.value = StreamingRecorderState.Error("Kayıt başlatılamadı. Lütfen tekrar deneyin.")
            return false
        }

        _state.value = StreamingRecorderState.Recording

        val bytesPerMs = (sampleRateHz * 2L) / 1000L // 16-bit mono = 2 bytes/sample
        val maxAyahBytes = (maxAyahDurationMs * bytesPerMs).toInt()
        val readShorts = ShortArray(maxOf(minBuf / 2, 1024))

        recordJob = scope.launch {
            val vadDecider = VadSegmentDecider()
            val segmentBuffer = ByteArrayOutputStream(32 * 1024)
            var segmentStartOffsetSec = 0
            var segmentRmsAccumulator = 0.0
            var segmentRmsCount = 0
            var highEnergyFrames = 0
            var totalFrames = 0
            val levels = ArrayDeque<Float>(28).apply {
                repeat(28) { addLast(0.06f) }
            }
            var lastTickMs = System.currentTimeMillis()
            var lastPartialEmitMs = lastTickMs

            fun flushSegment(minDurationMs: Long, forceEmitEvenIfQuiet: Boolean = false) {
                val minBytes = (minDurationMs * bytesPerMs).toInt()
                if (segmentBuffer.size() < minBytes) {
                    segmentBuffer.reset()
                    segmentRmsAccumulator = 0.0
                    segmentRmsCount = 0
                    highEnergyFrames = 0
                    totalFrames = 0
                    vadDecider.reset()
                    return
                }

                val pcm = segmentBuffer.toByteArray()
                val avgDb = if (segmentRmsCount > 0) {
                    (segmentRmsAccumulator / segmentRmsCount).toFloat()
                } else 0f
                val isClipped = avgDb > 84f && highEnergyFrames >= (totalFrames * 0.92)
                val isQuiet = avgDb < 30f && !vadDecider.hasMeaningfulSpeech()
                val isLikelyNoise = isClipped || (isQuiet && !forceEmitEvenIfQuiet)

                val wav = PcmToWavConverter.pcmToWav(
                    pcmBytes = pcm,
                    sampleRateHz = sampleRateHz,
                    channels = 1,
                    bitsPerSample = 16
                )
                val targetAyah = activeTargetAyah.get().takeIf { it > 0 }
                _segments.tryEmit(
                    AudioSegment(
                        segmentIndex = segmentIndex++,
                        pcm16kMonoBytes = pcm,
                        wavBytes = wav,
                        durationMs = (pcm.size / bytesPerMs).coerceAtLeast(1L),
                        startOffsetSeconds = segmentStartOffsetSec,
                        rmsDecibels = avgDb,
                        isLikelyNoise = isLikelyNoise,
                        targetAyahNumber = targetAyah
                    )
                )

                segmentBuffer.reset()
                segmentRmsAccumulator = 0.0
                segmentRmsCount = 0
                highEnergyFrames = 0
                totalFrames = 0
                vadDecider.reset()
            }

            try {
                while (isActive && isRunning.get()) {
                    if (isPaused.get()) {
                        lastTickMs = System.currentTimeMillis()
                        delay(80L)
                        continue
                    }

                    val readCount = recorder.read(readShorts, 0, readShorts.size)
                    val nowMs = System.currentTimeMillis()
                    val deltaMs = (nowMs - lastTickMs).coerceIn(1L, 500L)
                    lastTickMs = nowMs

                    if (readCount < 0) {
                        _state.value = StreamingRecorderState.Error(
                            "Mikrofon ses okuma hatası (kod: $readCount). Kayıt durduruldu."
                        )
                        break
                    }
                    if (readCount == 0) {
                        delay(15L)
                        continue
                    }

                    elapsedMs += deltaMs

                    var sumSquares = 0.0
                    val chunkBytes = ByteBuffer.allocate(readCount * 2).order(ByteOrder.LITTLE_ENDIAN)
                    for (i in 0 until readCount) {
                        val s = readShorts[i]
                        chunkBytes.putShort(s)
                        val norm = s.toDouble() / Short.MAX_VALUE.toDouble()
                        sumSquares += norm * norm
                    }
                    val rms = sqrt(sumSquares / readCount.coerceAtLeast(1))
                    val db = if (rms > 1e-6) (20.0 * log10(rms) + 90.0).coerceIn(0.0, 96.0) else 0.0
                    val normalized = (db / 78.0).toFloat().coerceIn(0.05f, 1f)

                    if (levels.size >= 28) levels.removeFirst()
                    levels.addLast(normalized)

                    _telemetry.value = StreamingTelemetry(
                        decibels = db.toFloat(),
                        normalizedLevel = normalized,
                        recentLevels = levels.toList(),
                        elapsedSeconds = (elapsedMs / 1000L).toInt()
                    )

                    if (segmentBuffer.size() == 0) {
                        segmentStartOffsetSec = (elapsedMs / 1000L).toInt()
                    }
                    segmentBuffer.write(chunkBytes.array())
                    segmentRmsAccumulator += db
                    segmentRmsCount++
                    totalFrames++
                    if (db >= 42.0) highEnergyFrames++

                    val frameMs = (readCount.toLong() * 1000L) / sampleRateHz.toLong()
                    val shouldCut = vadDecider.onFrame(db = db, frameDurationMs = frameMs)

                    // Emit a non-destructive rolling snapshot every ~2.0s during active speech for real-time Whisper tracking
                    val bufferedBytes = segmentBuffer.size()
                    if (vadDecider.hasMeaningfulSpeech() &&
                        bufferedBytes >= (1_200L * bytesPerMs).toInt() &&
                        (nowMs - lastPartialEmitMs) >= 2_000L
                    ) {
                        lastPartialEmitMs = nowMs
                        val partialPcm = segmentBuffer.toByteArray()
                        val avgDbPartial = if (segmentRmsCount > 0) (segmentRmsAccumulator / segmentRmsCount).toFloat() else db.toFloat()
                        _partialSnapshots.tryEmit(
                            AudioSegment(
                                segmentIndex = segmentIndex,
                                pcm16kMonoBytes = partialPcm,
                                wavBytes = ByteArray(0),
                                durationMs = (partialPcm.size / bytesPerMs).coerceAtLeast(1L),
                                startOffsetSeconds = segmentStartOffsetSec,
                                rmsDecibels = avgDbPartial,
                                isLikelyNoise = false,
                                targetAyahNumber = activeTargetAyah.get().takeIf { it > 0 }
                            )
                        )
                    }

                    if (currentMode == RecitationCaptureMode.CONTINUOUS_VAD) {
                        if (shouldCut && vadDecider.hasMeaningfulSpeech()) {
                            flushSegment(minDurationMs = 900L)
                            lastPartialEmitMs = nowMs
                        } else if (segmentBuffer.size() >= (15_000L * bytesPerMs).toInt()) {
                            flushSegment(minDurationMs = 900L)
                            lastPartialEmitMs = nowMs
                        }
                    } else {
                        // AYAH_BY_AYAH safety cap so inline WAV stays far below 20 MB
                        if (segmentBuffer.size() >= maxAyahBytes) {
                            flushSegment(minDurationMs = 600L, forceEmitEvenIfQuiet = true)
                            isRunning.set(false)
                            break
                        }
                    }
                }

                // On explicit stop/submit ("Kontrol Et") or clean tail in continuous mode
                if (emitOnStop.get()) {
                    flushSegment(minDurationMs = 500L, forceEmitEvenIfQuiet = true)
                } else if (currentMode == RecitationCaptureMode.CONTINUOUS_VAD && !isPaused.get()) {
                    if (vadDecider.hasMeaningfulSpeech()) {
                        flushSegment(minDurationMs = 700L)
                    }
                }
            } finally {
                isRunning.set(false)
                emitOnStop.set(false)
                cleanupRecorder()
                if (_state.value !is StreamingRecorderState.Error) {
                    _state.value = StreamingRecorderState.Idle
                }
            }
        }

        return true
    }

    fun updateTargetAyah(ayahNumber: Int?) {
        activeTargetAyah.set(ayahNumber ?: -1)
    }

    /**
     * Stops recording and forces the full buffered ayah recording to be emitted for AI analysis.
     */
    suspend fun finishAndEmit(targetAyahNumber: Int? = null) {
        if (targetAyahNumber != null) {
            activeTargetAyah.set(targetAyahNumber)
        }
        emitOnStop.set(true)
        isRunning.set(false)
        isPaused.set(false)
        recordJob?.join()
        recordJob = null
        cleanupRecorder()
        _state.value = StreamingRecorderState.Idle
    }

    fun pause() {
        if (isRunning.get() && !isPaused.get()) {
            isPaused.set(true)
            _state.value = StreamingRecorderState.Paused
        }
    }

    fun resume() {
        if (isRunning.get() && isPaused.get()) {
            isPaused.set(false)
            _state.value = StreamingRecorderState.Recording
        }
    }

    suspend fun stopAndAwait(emitTail: Boolean = false) {
        emitOnStop.set(emitTail)
        isRunning.set(false)
        isPaused.set(false)
        recordJob?.join()
        recordJob = null
        cleanupRecorder()
        _state.value = StreamingRecorderState.Idle
    }

    fun stop(emitTail: Boolean = false) {
        emitOnStop.set(emitTail)
        isRunning.set(false)
        isPaused.set(false)
        if (!emitTail) {
            recordJob?.cancel()
            recordJob = null
            cleanupRecorder()
            _state.value = StreamingRecorderState.Idle
        }
    }

    fun resetError() {
        if (_state.value is StreamingRecorderState.Error) {
            _state.value = StreamingRecorderState.Idle
        }
    }

    private fun cleanupRecorder() {
        audioRecord?.let { rec ->
            runCatching {
                if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    rec.stop()
                }
                rec.release()
            }
        }
        audioRecord = null
    }
}
