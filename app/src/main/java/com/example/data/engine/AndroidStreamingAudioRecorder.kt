package com.example.data.engine

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import com.example.domain.model.AudioSegment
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
 * Foreground-only AudioRecord streaming capturer.
 * Captures 16 kHz mono 16-bit PCM ONLY when explicitly started by the user and emits
 * manageable ~3-second WAV-wrapped segments with RMS level & noise estimation.
 */
class AndroidStreamingAudioRecorder(
    private val context: Context,
    private val sampleRateHz: Int = 16_000,
    private val segmentDurationMs: Long = 3_200L
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow<StreamingRecorderState>(StreamingRecorderState.Idle)
    val state: StateFlow<StreamingRecorderState> = _state.asStateFlow()

    private val _telemetry = MutableStateFlow(StreamingTelemetry())
    val telemetry: StateFlow<StreamingTelemetry> = _telemetry.asStateFlow()

    private val _segments = MutableSharedFlow<AudioSegment>(
        replay = 0,
        extraBufferCapacity = 4,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val segments: SharedFlow<AudioSegment> = _segments.asSharedFlow()

    private var recordJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private val isPaused = AtomicBoolean(false)
    private val isRunning = AtomicBoolean(false)

    private var elapsedMs: Long = 0L
    private var segmentIndex: Int = 0

    fun hasMicrophonePermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

    fun start(): Boolean {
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
        val targetSegmentBytes = (segmentDurationMs * bytesPerMs).toInt()
        val readShorts = ShortArray(minBuf / 2)

        recordJob = scope.launch {
            val segmentBuffer = ByteArrayOutputStream(targetSegmentBytes + 2048)
            var segmentStartOffsetSec = 0
            var segmentRmsAccumulator = 0.0
            var segmentRmsCount = 0
            var highEnergyFrames = 0
            var totalFrames = 0
            val levels = ArrayDeque<Float>(28).apply {
                repeat(28) { addLast(0.06f) }
            }
            var lastTickMs = System.currentTimeMillis()

            try {
                while (isActive && isRunning.get()) {
                    if (isPaused.get()) {
                        lastTickMs = System.currentTimeMillis()
                        delay(80L)
                        continue
                    }

                    val readCount = recorder.read(readShorts, 0, readShorts.size)
                    val nowMs = System.currentTimeMillis()
                    val deltaMs = (nowMs - lastTickMs).coerceIn(0L, 500L)
                    lastTickMs = nowMs

                    if (readCount < 0) {
                        _state.value = StreamingRecorderState.Error(
                            "Mikrofon ses okuma hatası (kod: $readCount). Kayıt durduruldu."
                        )
                        break
                    }
                    if (readCount == 0) {
                        delay(20L)
                        continue
                    }

                    elapsedMs += deltaMs

                    // Convert samples to little-endian PCM bytes and compute RMS energy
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

                    if (segmentBuffer.size() >= targetSegmentBytes) {
                        val pcm = segmentBuffer.toByteArray()
                        val avgDb = if (segmentRmsCount > 0) {
                            (segmentRmsAccumulator / segmentRmsCount).toFloat()
                        } else 0f
                        val isLikelyNoise = avgDb < 34f ||
                            (avgDb > 82f && highEnergyFrames >= (totalFrames * 0.9))

                        val wav = PcmToWavConverter.pcmToWav(
                            pcmBytes = pcm,
                            sampleRateHz = sampleRateHz,
                            channels = 1,
                            bitsPerSample = 16
                        )

                        _segments.tryEmit(
                            AudioSegment(
                                segmentIndex = segmentIndex++,
                                pcm16kMonoBytes = pcm,
                                wavBytes = wav,
                                durationMs = (pcm.size / bytesPerMs).coerceAtLeast(1L),
                                startOffsetSeconds = segmentStartOffsetSec,
                                rmsDecibels = avgDb,
                                isLikelyNoise = isLikelyNoise
                            )
                        )

                        segmentBuffer.reset()
                        segmentRmsAccumulator = 0.0
                        segmentRmsCount = 0
                        highEnergyFrames = 0
                        totalFrames = 0
                    }
                }

                // Emit tail segment if substantial audio (>= 1.2s) was buffered on clean stop
                val minTailBytes = (1_200L * bytesPerMs).toInt()
                if (segmentBuffer.size() >= minTailBytes && !isPaused.get()) {
                    val pcm = segmentBuffer.toByteArray()
                    val avgDb = if (segmentRmsCount > 0) {
                        (segmentRmsAccumulator / segmentRmsCount).toFloat()
                    } else 0f
                    val wav = PcmToWavConverter.pcmToWav(
                        pcmBytes = pcm,
                        sampleRateHz = sampleRateHz,
                        channels = 1,
                        bitsPerSample = 16
                    )
                    _segments.tryEmit(
                        AudioSegment(
                            segmentIndex = segmentIndex++,
                            pcm16kMonoBytes = pcm,
                            wavBytes = wav,
                            durationMs = (pcm.size / bytesPerMs).coerceAtLeast(1L),
                            startOffsetSeconds = segmentStartOffsetSec,
                            rmsDecibels = avgDb,
                            isLikelyNoise = avgDb < 34f
                        )
                    )
                }
            } finally {
                isRunning.set(false)
                cleanupRecorder()
                if (_state.value !is StreamingRecorderState.Error) {
                    _state.value = StreamingRecorderState.Idle
                }
            }
        }

        return true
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

    suspend fun stopAndAwait() {
        isRunning.set(false)
        isPaused.set(false)
        recordJob?.cancelAndJoin()
        recordJob = null
        cleanupRecorder()
        _state.value = StreamingRecorderState.Idle
    }

    fun stop() {
        isRunning.set(false)
        isPaused.set(false)
        recordJob?.cancel()
        recordJob = null
        cleanupRecorder()
        _state.value = StreamingRecorderState.Idle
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
