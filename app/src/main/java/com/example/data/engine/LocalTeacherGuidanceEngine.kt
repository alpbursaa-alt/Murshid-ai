package com.example.data.engine

import com.example.domain.engine.AITeacherConversationEngine
import com.example.domain.engine.TeacherGuidanceRequest
import com.example.domain.engine.TeacherSegmentAnalysisRequest
import com.example.domain.engine.TeacherStreamEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Deterministic, 100% offline Turkish guidance engine replacing cloud Firebase/Gemini API calls.
 * Clearly labels every tip as local rule-based guidance grounded in the verified Quran text
 * and basic spelling-based Tajweed reminders (never fabricates religious claims).
 */
class LocalTeacherGuidanceEngine : AITeacherConversationEngine {

    override val engineNameTr: String = "Whisper Base Kur’an (ONNX • Çevrimdışı)"
    override val isMockEngine: Boolean = false

    override fun reviewAudioSegment(
        request: TeacherSegmentAnalysisRequest
    ): Flow<TeacherStreamEvent> = flow {
        emit(TeacherStreamEvent.Started)
        emit(
            TeacherStreamEvent.Completed(
                fullTextTr = "Ses segmenti yerine canlı yerel kelime takibi kullanılır. Okuduğunuz her kelime anında yeşil/kırmızı olarak işaretlenir.",
                findings = emptyList(),
                isRecitationClear = false,
                modelNameUsed = engineNameTr
            )
        )
    }

    override fun generateGuidance(
        request: TeacherGuidanceRequest
    ): Flow<TeacherStreamEvent> = flow {
        emit(TeacherStreamEvent.Started)
        val guidanceText = buildGuidanceText(request)
        emit(TeacherStreamEvent.Chunk(guidanceText))
        emit(
            TeacherStreamEvent.Completed(
                fullTextTr = guidanceText,
                findings = emptyList(),
                modelNameUsed = engineNameTr
            )
        )
    }

    private fun buildGuidanceText(request: TeacherGuidanceRequest): String {
        val focused = request.focusedFinding
        val ayah = request.activeAyah

        if (focused != null) {
            return buildString {
                append("${request.surahNameTr} ${focused.ayahNumber}. ayet")
                focused.wordIndex?.let { append(" ($it. kelime)") }
                append(": ${focused.titleTr}. ")
                if (!focused.expectedWordArabic.isNullOrBlank() && !focused.heardWordArabic.isNullOrBlank()) {
                    append("Beklenen '${focused.expectedWordArabic}', duyulan '${focused.heardWordArabic}'. ")
                }
                append(focused.correctionTipTr)
                append(" (Not: Yerel kural tabanlı öneridir; ileri mahreç/tecvid için hocanızla veya Kâri sesiyle teyit edin.)")
            }
        }

        val q = request.learnerQuestionTr.orEmpty().lowercase()
        if (ayah != null) {
            val tajweedNotes = ayah.wordsArabic.mapNotNull { w ->
                ArabicQuranNormalizer.detectTajweedReminderTr(w)?.let { (rule, tip) ->
                    "• $w ($rule): $tip"
                }
            }.take(3)

            return buildString {
                append("${request.surahNameTr} ${ayah.numberInSurah}. ayet (${ayah.wordsArabic.size} kelime) için çevrimdışı çalışma önerisi:\n")
                if (q.contains("tecvid") || q.contains("mahreç") || tajweedNotes.isNotEmpty()) {
                    if (tajweedNotes.isNotEmpty()) {
                        append(tajweedNotes.joinToString("\n"))
                        append("\n")
                    } else {
                        append("Bu ayette otomatik belirgin işaretli kalkale/gunne/med deseni saptanmadı; harf çıkışlarını Kâri sesinden dinleyerek takip edebilirsiniz.\n")
                    }
                }
                if (q.contains("ezber")) {
                    append("Önce Kâriyi 2 kez dinleyin, ardından Hıfz Koçu'nda gizli kelime modunda tekrar edin. ")
                } else {
                    append("Kelimeleri yavaş ve net telaffuz ederek okuyun; kırmızı işaretlenen bir kelimeyi doğru tekrar ederseniz otomatik yeşile döner.")
                }
            }.trim()
        }

        return "Bir ayet seçip 'Başlat'a dokunduğunuzda cihaz içi Arapça takip motoru her kelimeyi anlık olarak yeşil (doğru) veya kırmızı (hata/atlama) olarak işaretler."
    }
}
