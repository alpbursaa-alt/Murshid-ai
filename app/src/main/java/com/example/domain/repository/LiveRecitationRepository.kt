package com.example.domain.repository

import com.example.data.engine.FastConformerModelState
import com.example.data.engine.WhisperModelState
import com.example.domain.model.LiveRecitationSessionSnapshot
import com.example.domain.model.RecitationCaptureMode
import com.example.domain.model.RecitationFinding
import com.example.domain.model.RecitationReference
import kotlinx.coroutines.flow.StateFlow

interface LiveRecitationRepository {
    val session: StateFlow<LiveRecitationSessionSnapshot>
    val whisperModelState: StateFlow<WhisperModelState>
    val fastConformerModelState: StateFlow<FastConformerModelState>

    fun downloadWhisperModel()
    fun cancelWhisperModelDownload()
    fun deleteWhisperModel()
    fun refreshWhisperModelStatus()

    fun downloadFastConformerModel()
    fun cancelFastConformerModelDownload()
    fun deleteFastConformerModel()
    fun downloadBothModels()

    suspend fun loadSurahRange(
        surahNumber: Int = 1,
        startAyah: Int = 1,
        endAyah: Int? = null
    )
    suspend fun refreshAvailableSurahs()
    fun setCaptureMode(mode: RecitationCaptureMode)

    fun startSession()
    fun pauseSession()
    fun resumeSession()
    fun submitAyahRecording()
    fun stopSession(logPracticeIfEligible: Boolean = true)
    fun retryLastFailedSegment()

    fun selectAyahInRange(ayahNumber: Int)
    fun startRepeatAyah(ayahNumber: Int)
    fun stopRepeatMode()

    fun requestTeacherGuidance(
        questionTr: String? = null,
        finding: RecitationFinding? = null
    )

    suspend fun resolveReferenceAudio(surahNumber: Int, ayahNumber: Int): RecitationReference?
    fun clearError()
    fun release()
}
