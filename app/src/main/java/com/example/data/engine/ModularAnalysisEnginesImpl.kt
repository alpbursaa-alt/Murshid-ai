package com.example.data.engine

import com.example.data.local.dao.QuranDao
import com.example.domain.engine.ReferenceRecitationProvider
import com.example.domain.model.AlignedQuranWord
import com.example.domain.model.QuranReciters
import com.example.domain.model.RecitationReference
import com.example.domain.model.WordAlignmentStatus
import com.example.domain.model.WordAssessment
import com.example.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.first

/**
 * Reference recitation provider backed by the user's selected QuranReciter (EveryAyah CDN)
 * with Room local-file fallback when verified local recordings exist.
 */
class RoomReferenceRecitationProvider(
    private val quranDao: QuranDao,
    private val settingsRepository: SettingsRepository? = null
) : ReferenceRecitationProvider {

    override suspend fun getReferenceForAyah(
        surahNumber: Int,
        ayahNumber: Int
    ): RecitationReference? {
        val localRefs = quranDao.getRecitationReferencesForAyah(surahNumber, ayahNumber)
        val localFile = localRefs.firstOrNull { it.isLocalFile }
        if (localFile != null) {
            return RecitationReference(
                id = localFile.id,
                reciterId = localFile.reciterId,
                reciterNameTr = localFile.reciterNameTr,
                surahNumber = localFile.surahNumber,
                ayahNumber = localFile.ayahNumber,
                audioUri = localFile.audioUri,
                isLocalFile = true,
                durationMs = localFile.durationMs,
                bitrateKbps = localFile.bitrateKbps,
                sourceLabel = localFile.sourceLabel
            )
        }

        val reciterId = runCatching { settingsRepository?.preferences?.first()?.selectedReciterId }.getOrNull()
        val reciter = QuranReciters.byId(reciterId)
        return RecitationReference(
            reciterId = reciter.id,
            reciterNameTr = reciter.nameTr,
            surahNumber = surahNumber,
            ayahNumber = ayahNumber,
            audioUri = reciter.buildAyahAudioUrl(surahNumber, ayahNumber),
            isLocalFile = false,
            bitrateKbps = reciter.bitrateKbps,
            sourceLabel = "EveryAyah CDN (${reciter.styleTr})"
        )
    }

    override suspend fun getReferencesForSurah(surahNumber: Int): List<RecitationReference> {
        val ayahs = quranDao.getAyahsOnce(surahNumber)
        return ayahs.mapNotNull { getReferenceForAyah(surahNumber, it.numberInSurah) }
    }
}

/**
 * Pure, testable word-level alignment merger.
 * Applies Gemini's 1-based WordAssessment list onto the target ayah's AlignedQuranWord slice.
 */
object WordAssessmentMerger {
    fun applyToAyah(
        currentWords: List<AlignedQuranWord>,
        targetAyahNumber: Int,
        assessments: List<WordAssessment>
    ): List<AlignedQuranWord> {
        if (assessments.isEmpty()) return currentWords
        val byIndex = assessments.associateBy { it.wordIndexInAyah }
        return currentWords.map { word ->
            if (word.ayahNumber != targetAyahNumber) {
                word
            } else {
                val match = byIndex[word.wordIndexInAyah]
                if (match != null) {
                    word.copy(
                        status = match.status,
                        heardWordArabic = match.heardWordArabic
                    )
                } else {
                    word
                }
            }
        }
    }

    fun resetAyahWords(
        currentWords: List<AlignedQuranWord>,
        targetAyahNumber: Int
    ): List<AlignedQuranWord> = currentWords.map { word ->
        if (word.ayahNumber == targetAyahNumber) {
            word.copy(
                status = if (word.wordIndexInAyah == 1) WordAlignmentStatus.ACTIVE
                else WordAlignmentStatus.PENDING,
                heardWordArabic = null
            )
        } else {
            word
        }
    }
}
