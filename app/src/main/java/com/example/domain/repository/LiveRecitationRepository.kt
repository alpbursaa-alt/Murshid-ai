package com.example.domain.repository

import com.example.domain.model.AnalysisMode
import com.example.domain.model.LiveRecitationSessionSnapshot
import com.example.domain.model.RecitationFinding
import com.example.domain.model.RecitationReference
import kotlinx.coroutines.flow.StateFlow

interface LiveRecitationRepository {
    val session: StateFlow<LiveRecitationSessionSnapshot>

    suspend fun loadAlFatihaRange(startAyah: Int = 1, endAyah: Int = 7)
    fun setAnalysisMode(mode: AnalysisMode)

    fun startSession()
    fun pauseSession()
    fun resumeSession()
    fun stopSession(logPracticeIfEligible: Boolean = true)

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
