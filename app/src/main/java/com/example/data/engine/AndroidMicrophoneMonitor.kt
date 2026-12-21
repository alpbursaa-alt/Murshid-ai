package com.example.data.engine

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import com.example.domain.engine.AnalysisEngineStatus
import com.example.domain.engine.AudioAnalysisEngine
import com.example.domain.engine.AudioCaptureState
import com.example.domain.engine.LiveAudioTelemetry
import com.example.domain.engine.RecitationAnalysisResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Genuine microphone PCM amplitude monitor using Android AudioRecord.
 * Does NOT generate fake Tajweed or Makharij corrections.
 */
class AndroidMicrophoneMonitor(
    private val context: Context
) : AudioAnalysisEngine {

    override val engineStatus: AnalysisEngineStatus = AnalysisEngineStatus.AUDIO_CAPTURE_ONLY

    private val _captureState = MutableStateFlow<AudioCaptureState>(AudioCaptureState.Idle)
    override val captureState: StateFlow<AudioCaptureState> = _captureState.asStateFlow()

    private val _telemetry = MutableStateFlow(LiveAudioTelemetry())
    override val telemetry: StateFlow<LiveAudioTelemetry> = _telemetry.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var captureJob: Job? = null
    private var audioRecord: AudioRecord? = null

    override fun startCapture(): Boolean {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            _captureState.value = AudioCaptureState.PermissionRequired
            return false
        }

        stopCapture()

        val sampleRate = 16000
        val minBuffer = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuffer <= 0) {
            _captureState.value = AudioCaptureState.Error("Mikrofon donanımı başlatılamadı.")
            return false
        }

        return try {
            val recorder = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuffer * 2
            )
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                _captureState.value = AudioCaptureState.Error("Mikrofon kaydı başlatılamadı.")
                return false
            }

            audioRecord = recorder
            recorder.startRecording()
            _captureState.value = AudioCaptureState.Capturing

            val startTimeMs = System.currentTimeMillis()
            val buffer = ShortArray(minBuffer)
            val history = ArrayDeque<Float>(28)
            repeat(28) { history.addLast(0.04f) }

            captureJob = scope.launch {
                try {
                    while (isActive && recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        val readCount = recorder.read(buffer, 0, buffer.size)
                        if (readCount > 0) {
                            var sumSquares = 0.0
                            for (i in 0 until readCount) {
                                val sample = buffer[i].toDouble()
                                sumSquares += sample * sample
                            }
                            val rms = sqrt(sumSquares / readCount)
                            val db = if (rms > 1.0) (20.0 * log10(rms / 32767.0)).toFloat() else -60f
                            val normalized = ((db + 55f) / 45f).coerceIn(0.04f, 1.0f)

                            if (history.size >= 28) history.removeFirst()
                            history.addLast(normalized)

                            val elapsed = ((System.currentTimeMillis() - startTimeMs) / 1000L).toInt()
                            _telemetry.value = LiveAudioTelemetry(
                                normalizedAmplitude = normalized,
                                decibels = db,
                                recentLevels = history.toList(),
                                elapsedSeconds = elapsed
                            )
                        }
                    }
                } catch (e: SecurityException) {
                    _captureState.value = AudioCaptureState.PermissionRequired
                } catch (e: Exception) {
                    _captureState.value = AudioCaptureState.Error("Mikrofon okunurken hata oluştu.")
                }
            }
            true
        } catch (e: SecurityException) {
            _captureState.value = AudioCaptureState.PermissionRequired
            false
        } catch (e: Exception) {
            _captureState.value = AudioCaptureState.Error("Mikrofon erişimi açılamadı.")
            false
        }
    }

    override fun stopCapture() {
        captureJob?.cancel()
        captureJob = null
        audioRecord?.let { rec ->
            runCatching {
                if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    rec.stop()
                }
                rec.release()
            }
        }
        audioRecord = null
        _captureState.value = AudioCaptureState.Idle
        _telemetry.value = LiveAudioTelemetry(elapsedSeconds = _telemetry.value.elapsedSeconds)
    }

    override suspend fun analyzeCurrentSession(
        surahNumber: Int,
        ayahNumber: Int,
        expectedArabicText: String
    ): RecitationAnalysisResult {
        // Honest contract: no validated Tajweed/Makharij model is connected yet.
        return RecitationAnalysisResult.NotAvailableYet
    }
}
