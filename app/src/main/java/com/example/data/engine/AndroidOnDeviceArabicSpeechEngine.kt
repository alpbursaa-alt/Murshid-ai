package com.example.data.engine

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

data class LocalSpeechTranscriptEvent(
    val utteranceId: Int,
    val transcriptArabic: String,
    val isFinal: Boolean
)

data class StreamingAudioTelemetry(
    val decibels: Float = 0f,
    val recentLevels: List<Float> = List(28) { 0.06f },
    val elapsedSeconds: Int = 0
)

sealed class LocalSpeechEngineState {
    data object Idle : LocalSpeechEngineState()
    data object Starting : LocalSpeechEngineState()
    data class Listening(val isOnDevice: Boolean) : LocalSpeechEngineState()
    data object Paused : LocalSpeechEngineState()
    data class Error(val messageTr: String, val isRecoverable: Boolean = true) : LocalSpeechEngineState()
}

/**
 * Fully local / on-device Arabic speech recognition engine powered by Android's built-in
 * SpeechRecognizer (API 31+ createOnDeviceSpeechRecognizer with EXTRA_PREFER_OFFLINE fallback).
 * Zero Firebase, zero Gemini API, zero cloud API keys required.
 */
class AndroidOnDeviceArabicSpeechEngine(
    private val context: Context
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var isListeningRequested = false
    private var isUsingOnDevice = false
    private var sessionStartMillis = 0L
    private var restartRunnable: Runnable? = null
    private val utteranceCounter = AtomicInteger(0)
    private var currentUtteranceId = 0

    private val _state = MutableStateFlow<LocalSpeechEngineState>(LocalSpeechEngineState.Idle)
    val state: StateFlow<LocalSpeechEngineState> = _state.asStateFlow()

    private val _transcripts = MutableSharedFlow<LocalSpeechTranscriptEvent>(extraBufferCapacity = 32)
    val transcripts: SharedFlow<LocalSpeechTranscriptEvent> = _transcripts.asSharedFlow()

    private val _telemetry = MutableSharedFlow<StreamingAudioTelemetry>(extraBufferCapacity = 16)
    val telemetry: SharedFlow<StreamingAudioTelemetry> = _telemetry.asSharedFlow()

    private val levelHistory = ArrayDeque<Float>(28).apply {
        repeat(28) { add(0.06f) }
    }

    fun isOnDeviceAvailable(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        } else {
            SpeechRecognizer.isRecognitionAvailable(context)
        }
    }

    fun start() {
        runOnMain {
            isListeningRequested = true
            sessionStartMillis = System.currentTimeMillis()
            _state.value = LocalSpeechEngineState.Starting
            ensureRecognizerAndListen()
        }
    }

    fun pause() {
        runOnMain {
            isListeningRequested = false
            cancelPendingRestart()
            runCatching { recognizer?.stopListening() }
            _state.value = LocalSpeechEngineState.Paused
        }
    }

    fun resume() {
        runOnMain {
            isListeningRequested = true
            _state.value = LocalSpeechEngineState.Starting
            ensureRecognizerAndListen()
        }
    }

    fun stop() {
        runOnMain {
            isListeningRequested = false
            cancelPendingRestart()
            runCatching {
                recognizer?.stopListening()
                recognizer?.cancel()
            }
            _state.value = LocalSpeechEngineState.Idle
        }
    }

    fun resetError() {
        if (_state.value is LocalSpeechEngineState.Error) {
            _state.value = LocalSpeechEngineState.Idle
        }
    }

    fun release() {
        runOnMain {
            isListeningRequested = false
            cancelPendingRestart()
            runCatching {
                recognizer?.cancel()
                recognizer?.destroy()
            }
            recognizer = null
            _state.value = LocalSpeechEngineState.Idle
        }
    }

    private fun ensureRecognizerAndListen() {
        if (recognizer == null) {
            val useOnDevice = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

            isUsingOnDevice = useOnDevice
            val created = runCatching {
                if (useOnDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                } else if (SpeechRecognizer.isRecognitionAvailable(context)) {
                    SpeechRecognizer.createSpeechRecognizer(context)
                } else {
                    null
                }
            }.getOrNull()

            if (created == null) {
                isListeningRequested = false
                _state.value = LocalSpeechEngineState.Error(
                    messageTr = "Bu cihazda yerleşik konuşma tanıma servisi bulunamadı. Android ayarlarından Google Konuşma Hizmetleri'ni etkinleştirin.",
                    isRecoverable = false
                )
                return
            }

            created.setRecognitionListener(listener)
            recognizer = created
        }

        currentUtteranceId = utteranceCounter.incrementAndGet()
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-SA")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar-SA")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2200L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 800L)
        }

        val started = runCatching {
            recognizer?.startListening(intent)
        }.isSuccess

        if (started) {
            _state.value = LocalSpeechEngineState.Listening(isOnDevice = isUsingOnDevice)
        } else {
            scheduleRestart(delayMs = 300L)
        }
    }

    private fun scheduleRestart(delayMs: Long = 180L) {
        cancelPendingRestart()
        if (!isListeningRequested) return
        val task = Runnable {
            if (isListeningRequested) {
                ensureRecognizerAndListen()
            }
        }
        restartRunnable = task
        mainHandler.postDelayed(task, delayMs)
    }

    private fun cancelPendingRestart() {
        restartRunnable?.let { mainHandler.removeCallbacks(it) }
        restartRunnable = null
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            if (isListeningRequested) {
                _state.value = LocalSpeechEngineState.Listening(isOnDevice = isUsingOnDevice)
            }
        }

        override fun onBeginningOfSpeech() = Unit

        override fun onRmsChanged(rmsdB: Float) {
            val normalized = ((rmsdB + 2f) / 14f).coerceIn(0.05f, 1f)
            val pseudoDb = (25f + normalized * 55f).coerceIn(20f, 85f)
            if (levelHistory.size >= 28) levelHistory.removeFirst()
            levelHistory.addLast(normalized)
            val elapsed = ((System.currentTimeMillis() - sessionStartMillis) / 1000L).toInt().coerceAtLeast(0)
            _telemetry.tryEmit(
                StreamingAudioTelemetry(
                    decibels = pseudoDb,
                    recentLevels = levelHistory.toList(),
                    elapsedSeconds = elapsed
                )
            )
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() = Unit

        override fun onError(error: Int) {
            if (!isListeningRequested) return
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                    // Normal silence between ayahs; keep listening seamlessly
                    scheduleRestart(delayMs = 150L)
                }
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                    runCatching { recognizer?.cancel() }
                    scheduleRestart(delayMs = 350L)
                }
                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> {
                    isListeningRequested = false
                    _state.value = LocalSpeechEngineState.Error(
                        messageTr = "Çevrimdışı Arapça (ar-SA) ses paketi cihazda yüklü değil. Android Ayarlar → Sistem → Diller / Konuşma Tanıma bölümünden Arapça paketini indirin.",
                        isRecoverable = false
                    )
                }
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                    isListeningRequested = false
                    _state.value = LocalSpeechEngineState.Error(
                        messageTr = "Mikrofon izni verilmedi. Lütfen uygulama ayarlarından mikrofon iznini açın.",
                        isRecoverable = false
                    )
                }
                SpeechRecognizer.ERROR_AUDIO -> {
                    scheduleRestart(delayMs = 450L)
                }
                else -> {
                    // For transient local recognizer hiccups, restart gently
                    if (abs(error) > 0) {
                        scheduleRestart(delayMs = 400L)
                    }
                }
            }
        }

        override fun onResults(results: Bundle?) {
            val best = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
            if (!best.isNullOrBlank()) {
                _transcripts.tryEmit(
                    LocalSpeechTranscriptEvent(
                        utteranceId = currentUtteranceId,
                        transcriptArabic = best,
                        isFinal = true
                    )
                )
            }
            if (isListeningRequested) {
                scheduleRestart(delayMs = 100L)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val best = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
            if (!best.isNullOrBlank()) {
                _transcripts.tryEmit(
                    LocalSpeechTranscriptEvent(
                        utteranceId = currentUtteranceId,
                        transcriptArabic = best,
                        isFinal = false
                    )
                )
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }
}
