package com.example.domain.engine

sealed class TeacherCapabilityStatus {
    data class Planned(val messageTr: String) : TeacherCapabilityStatus()
    data object Ready : TeacherCapabilityStatus()
}

data class TeacherExplanationRequest(
    val surahNumber: Int,
    val ayahNumber: Int,
    val arabicText: String,
    val turkishQuestion: String? = null
)

sealed class TeacherExplanationResult {
    data class PlannedNotice(val titleTr: String, val explanationTr: String) : TeacherExplanationResult()
    data class Success(val explanationTr: String, val correctionStepsTr: List<String>) : TeacherExplanationResult()
    data class Error(val messageTr: String) : TeacherExplanationResult()
}

/**
 * Abstraction for the personal AI Quran teacher workflow.
 * Separated from UI so a validated AI backend can be plugged in without refactoring screens.
 */
interface QuranAiTeacher {
    val status: TeacherCapabilityStatus
    suspend fun requestExplanation(request: TeacherExplanationRequest): TeacherExplanationResult
}
