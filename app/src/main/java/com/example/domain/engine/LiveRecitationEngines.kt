package com.example.domain.engine

import com.example.domain.model.AlignedQuranWord
import com.example.domain.model.AudioSegment
import com.example.domain.model.Ayah
import com.example.domain.model.RecitationFinding
import com.example.domain.model.RecitationReference
import com.example.domain.model.TeacherChatMessage
import kotlinx.coroutines.flow.Flow

/**
 * Modular engine boundaries for Quran recitation analysis.
 * General-purpose LLMs are NOT treated as authoritative Tajweed or Makharij evaluators;
 * specialized acoustic models can be plugged in behind these interfaces later.
 */

data class SpeechRecognitionOutcome(
    val recognizedWordsArabic: List<String>,
    val confidenceScore: Float?,
    val isComplete: Boolean,
    val notesTr: String,
    val isMockData: Boolean = false
)

interface QuranSpeechRecognitionEngine {
    val engineNameTr: String
    val isProductionValidated: Boolean
    suspend fun recognizeSegment(
        segment: AudioSegment,
        expectedAyahs: List<Ayah>
    ): SpeechRecognitionOutcome
}

data class AlignmentOutcome(
    val updatedWords: List<AlignedQuranWord>,
    val currentWordGlobalIndex: Int,
    val currentAyahNumber: Int?,
    val findings: List<RecitationFinding>
)

interface QuranWordAlignmentEngine {
    val engineNameTr: String
    val isProductionValidated: Boolean
    suspend fun alignRecognizedWords(
        recognizedWordsArabic: List<String>,
        currentWords: List<AlignedQuranWord>,
        timestampSeconds: Int
    ): AlignmentOutcome
}

data class PhoneticAssessmentOutcome(
    val findings: List<RecitationFinding>,
    val isComplete: Boolean,
    val notesTr: String
)

interface PhoneticAnalysisEngine {
    val engineNameTr: String
    val isProductionValidated: Boolean
    suspend fun analyzePhonetics(
        segment: AudioSegment,
        expectedAyah: Ayah,
        alignedWords: List<AlignedQuranWord>
    ): PhoneticAssessmentOutcome
}

data class TajweedAssessmentOutcome(
    val findings: List<RecitationFinding>,
    val isComplete: Boolean,
    val notesTr: String
)

interface TajweedAssessmentEngine {
    val engineNameTr: String
    val isProductionValidated: Boolean
    suspend fun assessTajweed(
        segment: AudioSegment,
        expectedAyah: Ayah,
        alignedWords: List<AlignedQuranWord>
    ): TajweedAssessmentOutcome
}

interface ReferenceRecitationProvider {
    suspend fun getReferenceForAyah(surahNumber: Int, ayahNumber: Int): RecitationReference?
    suspend fun getReferencesForSurah(surahNumber: Int): List<RecitationReference>
}

sealed class TeacherStreamEvent {
    data object Started : TeacherStreamEvent()
    data class Chunk(val accumulatedTextTr: String) : TeacherStreamEvent()
    data class Completed(
        val fullTextTr: String,
        val findings: List<RecitationFinding> = emptyList(),
        val wordAssessments: List<com.example.domain.model.WordAssessment> = emptyList(),
        val heardTranscriptArabic: String? = null,
        val scorePercent: Int? = null,
        val isRecitationClear: Boolean = false,
        val modelNameUsed: String? = null
    ) : TeacherStreamEvent()
    data class Error(val messageTr: String) : TeacherStreamEvent()
}

data class TeacherSegmentAnalysisRequest(
    val segment: AudioSegment,
    val surahNameTr: String,
    val expectedAyahs: List<Ayah>,
    val activeAyah: Ayah?,
    val specializedFindings: List<RecitationFinding>,
    val isRepeatingPassage: Boolean
)

data class TeacherGuidanceRequest(
    val surahNameTr: String,
    val activeAyah: Ayah?,
    val learnerQuestionTr: String?,
    val focusedFinding: RecitationFinding?,
    val conversationHistory: List<TeacherChatMessage>
)

interface AITeacherConversationEngine {
    val engineNameTr: String
    val isMockEngine: Boolean

    fun reviewAudioSegment(
        request: TeacherSegmentAnalysisRequest
    ): Flow<TeacherStreamEvent>

    fun generateGuidance(
        request: TeacherGuidanceRequest
    ): Flow<TeacherStreamEvent>
}
