package com.example.data.engine

import com.example.data.local.dao.QuranDao
import com.example.domain.engine.ReferenceRecitationProvider
import com.example.domain.model.AlignedQuranWord
import com.example.domain.model.RecitationReference
import com.example.domain.model.WordAlignmentStatus
import com.example.domain.model.WordAssessment

/**
 * Room-backed reference recitation metadata provider.
 * Resolves verified audio URLs / local URIs from RecitationReferenceEntity or AyahEntity.
 */
class RoomReferenceRecitationProvider(
    private val quranDao: QuranDao
) : ReferenceRecitationProvider {

    override suspend fun getReferenceForAyah(
        surahNumber: Int,
        ayahNumber: Int
    ): RecitationReference? {
        val refs = quranDao.getRecitationReferencesForAyah(surahNumber, ayahNumber)
        val preferred = refs.firstOrNull()
        if (preferred != null) {
            return RecitationReference(
                id = preferred.id,
                reciterId = preferred.reciterId,
                reciterNameTr = preferred.reciterNameTr,
                surahNumber = preferred.surahNumber,
                ayahNumber = preferred.ayahNumber,
                audioUri = preferred.audioUri,
                isLocalFile = preferred.isLocalFile,
                durationMs = preferred.durationMs,
                bitrateKbps = preferred.bitrateKbps,
                sourceLabel = preferred.sourceLabel
            )
        }
        val ayah = quranDao.getAyah(surahNumber, ayahNumber) ?: return null
        val fallbackUrl = ayah.audioUrl?.takeIf { it.isNotBlank() } ?: return null
        return RecitationReference(
            reciterId = "default_ref",
            reciterNameTr = "Mişârî Râşid el-Afâsî",
            surahNumber = surahNumber,
            ayahNumber = ayahNumber,
            audioUri = fallbackUrl,
            isLocalFile = false,
            sourceLabel = "Islamic Network CDN (Al Quran Cloud)"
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
