package com.example.domain.engine

import kotlinx.coroutines.flow.StateFlow

enum class AnalysisEngineStatus(val titleTr: String, val descriptionTr: String) {
    AUDIO_CAPTURE_ONLY(
        titleTr = "Canlı Mikrofon Altyapısı Etkin",
        descriptionTr = "Mikrofondan gerçek ses seviyesi ölçümü yapılır. Doğrulanmış Tecvid ve Mahreç ses analiz motoru henüz bağlı değildir."
    ),
    NOT_CONNECTED(
        titleTr = "Analiz Motoru Planlanan Özellik",
        descriptionTr = "Gelecek aşamada doğrulanmış fonetik ve kıraat analiz motoru bu arayüz üzerinden bağlanacaktır."
    )
}

sealed class AudioCaptureState {
    data object Idle : AudioCaptureState()
    data object PermissionRequired : AudioCaptureState()
    data object Capturing : AudioCaptureState()
    data class Error(val messageTr: String) : AudioCaptureState()
}

data class LiveAudioTelemetry(
    val normalizedAmplitude: Float = 0f,
    val decibels: Float = -60f,
    val recentLevels: List<Float> = List(28) { 0.04f },
    val elapsedSeconds: Int = 0
)

data class RecitationAnalysisIssue(
    val categoryTr: String,
    val wordArabic: String?,
    val explanationTr: String,
    val correctionTipTr: String
)

sealed class RecitationAnalysisResult {
    data object NotAvailableYet : RecitationAnalysisResult()
    data class Verified(val issues: List<RecitationAnalysisIssue>, val summaryTr: String) : RecitationAnalysisResult()
    data class Failed(val messageTr: String) : RecitationAnalysisResult()
}

/**
 * Abstraction for the future validated recitation/Tajweed acoustic analysis engine.
 * Current implementation only provides genuine microphone amplitude capture and NEVER
 * fabricates fake Tajweed or Makharij error reports.
 */
interface AudioAnalysisEngine {
    val engineStatus: AnalysisEngineStatus
    val captureState: StateFlow<AudioCaptureState>
    val telemetry: StateFlow<LiveAudioTelemetry>

    fun startCapture(): Boolean
    fun stopCapture()
    suspend fun analyzeCurrentSession(
        surahNumber: Int,
        ayahNumber: Int,
        expectedArabicText: String
    ): RecitationAnalysisResult
}
