package com.example.data.engine

import com.example.data.local.dao.QuranDao
import com.example.domain.engine.AITeacherConversationEngine
import com.example.domain.engine.AlignmentOutcome
import com.example.domain.engine.PhoneticAnalysisEngine
import com.example.domain.engine.PhoneticAssessmentOutcome
import com.example.domain.engine.QuranSpeechRecognitionEngine
import com.example.domain.engine.QuranWordAlignmentEngine
import com.example.domain.engine.ReferenceRecitationProvider
import com.example.domain.engine.SpeechRecognitionOutcome
import com.example.domain.engine.TajweedAssessmentEngine
import com.example.domain.engine.TajweedAssessmentOutcome
import com.example.domain.engine.TeacherGuidanceRequest
import com.example.domain.engine.TeacherSegmentAnalysisRequest
import com.example.domain.engine.TeacherStreamEvent
import com.example.domain.model.AlignedQuranWord
import com.example.domain.model.AudioSegment
import com.example.domain.model.Ayah
import com.example.domain.model.FindingCategory
import com.example.domain.model.RecitationFinding
import com.example.domain.model.RecitationReference
import com.example.domain.model.WordAlignmentStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.util.UUID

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
            reciterNameTr = "Doğrulanmış Referans Tilavet",
            surahNumber = surahNumber,
            ayahNumber = ayahNumber,
            audioUri = fallbackUrl,
            isLocalFile = false,
            sourceLabel = "Ayet Referans Meta Verisi"
        )
    }

    override suspend fun getReferencesForSurah(surahNumber: Int): List<RecitationReference> {
        val ayahs = quranDao.getAyahsOnce(surahNumber)
        return ayahs.mapNotNull { getReferenceForAyah(surahNumber, it.numberInSurah) }
    }
}

/**
 * Honest default specialized engines for real mode until domain-validated acoustic
 * Quran ASR / Tajweed / Makharij models are plugged in.
 * Explicitly reports INCOMPLETE_ANALYSIS or BACKGROUND_NOISE instead of pretending
 * to have validated Tajweed correctness.
 */
class PendingSpecializedQuranSpeechEngine : QuranSpeechRecognitionEngine {
    override val engineNameTr: String = "Kur'an ASR Motoru (Henüz Bağlanmadı)"
    override val isProductionValidated: Boolean = false

    override suspend fun recognizeSegment(
        segment: AudioSegment,
        expectedAyahs: List<Ayah>
    ): SpeechRecognitionOutcome {
        return SpeechRecognitionOutcome(
            recognizedWordsArabic = emptyList(),
            confidenceScore = null,
            isComplete = false,
            notesTr = if (segment.isLikelyNoise) {
                "Ses seviyesi düşük veya gürültülü; kelime tanıma tamamlanamadı."
            } else {
                "Özel Kur'an konuşma tanıma (ASR) modeli henüz bağlı değil; bölüm Firebase AI Logic öğretmen incelemesine iletildi."
            },
            isMockData = false
        )
    }
}

class PendingWordAlignmentEngine : QuranWordAlignmentEngine {
    override val engineNameTr: String = "Kelime Hizalama Motoru (Temel Altyapı)"
    override val isProductionValidated: Boolean = false

    override suspend fun alignRecognizedWords(
        recognizedWordsArabic: List<String>,
        currentWords: List<AlignedQuranWord>,
        timestampSeconds: Int
    ): AlignmentOutcome {
        val activeIdx = currentWords.indexOfFirst { it.status == WordAlignmentStatus.ACTIVE }
            .takeIf { it >= 0 }
            ?: currentWords.indexOfFirst { it.status == WordAlignmentStatus.PENDING }
        return AlignmentOutcome(
            updatedWords = currentWords,
            currentWordGlobalIndex = activeIdx,
            currentAyahNumber = currentWords.getOrNull(activeIdx)?.ayahNumber,
            findings = emptyList()
        )
    }
}

class PendingPhoneticAnalysisEngine : PhoneticAnalysisEngine {
    override val engineNameTr: String = "Mahreç / Fonetik Analiz Motoru (Planlanan)"
    override val isProductionValidated: Boolean = false

    override suspend fun analyzePhonetics(
        segment: AudioSegment,
        expectedAyah: Ayah,
        alignedWords: List<AlignedQuranWord>
    ): PhoneticAssessmentOutcome {
        val finding = if (segment.isLikelyNoise) {
            RecitationFinding(
                id = "noise_${segment.segmentIndex}_${UUID.randomUUID().toString().take(5)}",
                timestampSeconds = segment.startOffsetSeconds,
                surahNumber = expectedAyah.surahNumber,
                ayahNumber = expectedAyah.numberInSurah,
                category = FindingCategory.BACKGROUND_NOISE,
                confidenceLabelTr = "Ortam Algılama",
                titleTr = "Arka Plan Gürültüsü / Düşük Ses",
                explanationTr = "Bu bölümde konuşma sesi zayıf veya ortam gürültüsü yüksek algılandı.",
                correctionTipTr = "Mikrofona biraz daha yaklaşıp sessiz bir ortamda bu ayeti tekrar okuyabilirsiniz.",
                sourceLabelTr = engineNameTr,
                isMockData = false
            )
        } else {
            RecitationFinding(
                id = "ph_inc_${segment.segmentIndex}_${UUID.randomUUID().toString().take(5)}",
                timestampSeconds = segment.startOffsetSeconds,
                surahNumber = expectedAyah.surahNumber,
                ayahNumber = expectedAyah.numberInSurah,
                category = FindingCategory.INCOMPLETE_ANALYSIS,
                confidenceLabelTr = "Model Bekleniyor",
                titleTr = "Fonetik Analiz Tamamlanmadı",
                explanationTr = "Uzmanlaşmış Arapça harf/mahreç akustik modeli henüz entegre edilmediği için kesin mahreç değerlendirmesi üretilmedi.",
                correctionTipTr = "Referans tilaveti dinleyip kendi sesinizle karşılaştırabilirsiniz.",
                sourceLabelTr = engineNameTr,
                isMockData = false
            )
        }
        return PhoneticAssessmentOutcome(
            findings = listOf(finding),
            isComplete = false,
            notesTr = "Akustik fonetik model bekleniyor."
        )
    }
}

class PendingTajweedAssessmentEngine : TajweedAssessmentEngine {
    override val engineNameTr: String = "Tecvid Değerlendirme Motoru (Planlanan)"
    override val isProductionValidated: Boolean = false

    override suspend fun assessTajweed(
        segment: AudioSegment,
        expectedAyah: Ayah,
        alignedWords: List<AlignedQuranWord>
    ): TajweedAssessmentOutcome {
        return TajweedAssessmentOutcome(
            findings = emptyList(),
            isComplete = false,
            notesTr = "Doğrulanmış akustik Tecvid değerlendirme modeli henüz bağlı değil."
        )
    }
}

/**
 * Clearly separated UI-test MOCK engines.
 * NEVER used when AnalysisMode.FIREBASE_AI_LOGIC is active.
 * Every emitted finding carries isMockData = true and a clear TEST source label.
 */
class MockQuranSpeechRecognitionEngine : QuranSpeechRecognitionEngine {
    override val engineNameTr: String = "UI Test Mock ASR"
    override val isProductionValidated: Boolean = false

    override suspend fun recognizeSegment(
        segment: AudioSegment,
        expectedAyahs: List<Ayah>
    ): SpeechRecognitionOutcome {
        val nextWords = expectedAyahs.flatMap { it.wordsArabic }.take(3)
        return SpeechRecognitionOutcome(
            recognizedWordsArabic = nextWords,
            confidenceScore = 0.72f,
            isComplete = true,
            notesTr = "[UI TEST] Örnek kelime çıktısı üretildi.",
            isMockData = true
        )
    }
}

class MockWordAlignmentEngine : QuranWordAlignmentEngine {
    override val engineNameTr: String = "UI Test Mock Hizalama"
    override val isProductionValidated: Boolean = false

    override suspend fun alignRecognizedWords(
        recognizedWordsArabic: List<String>,
        currentWords: List<AlignedQuranWord>,
        timestampSeconds: Int
    ): AlignmentOutcome {
        if (currentWords.isEmpty()) {
            return AlignmentOutcome(currentWords, -1, null, emptyList())
        }
        val firstPending = currentWords.indexOfFirst {
            it.status == WordAlignmentStatus.PENDING || it.status == WordAlignmentStatus.ACTIVE
        }
        if (firstPending < 0) {
            return AlignmentOutcome(currentWords, currentWords.lastIndex, currentWords.last().ayahNumber, emptyList())
        }

        val advanceCount = 2.coerceAtMost(currentWords.size - firstPending)
        val updated = currentWords.mapIndexed { idx, word ->
            when {
                idx < firstPending -> word
                idx < firstPending + advanceCount -> {
                    val status = when {
                        idx % 7 == 4 -> WordAlignmentStatus.NEEDS_ATTENTION
                        idx % 9 == 5 -> WordAlignmentStatus.UNCERTAIN
                        else -> WordAlignmentStatus.RECOGNIZED
                    }
                    word.copy(status = status)
                }
                idx == firstPending + advanceCount -> word.copy(status = WordAlignmentStatus.ACTIVE)
                else -> word
            }
        }
        val activeIdx = (firstPending + advanceCount).coerceAtMost(updated.lastIndex)
        return AlignmentOutcome(
            updatedWords = updated,
            currentWordGlobalIndex = activeIdx,
            currentAyahNumber = updated[activeIdx].ayahNumber,
            findings = emptyList()
        )
    }
}

class MockAiTeacherConversationEngine : AITeacherConversationEngine {
    override val engineNameTr: String = "UI Test Mock Öğretmen"
    override val isMockEngine: Boolean = true

    override fun reviewAudioSegment(
        request: TeacherSegmentAnalysisRequest
    ): Flow<TeacherStreamEvent> = flow {
        emit(TeacherStreamEvent.Started)
        delay(350L)

        val ayah = request.activeAyah ?: request.expectedAyahs.firstOrNull()
        val ayahNum = ayah?.numberInSurah ?: 1
        val sampleWord = ayah?.wordsArabic?.firstOrNull()
        val categoryCycle = FindingCategory.entries
        val category = categoryCycle[request.segment.segmentIndex % categoryCycle.size]

        val (title, explanation, tip, rule) = when (category) {
            FindingCategory.CONFIRMED_TEXTUAL_MISTAKE -> Quad(
                "Örnek: Metin Atlaması (Test)",
                "Test simülasyonunda bu ayette bir kelimenin atlandığı varsayılmıştır. Gerçek ses analizi değildir.",
                "Ayetin başından yavaşça bir kez daha okuyarak kelimeleri tek tek takip edebilirsiniz.",
                null
            )
            FindingCategory.POSSIBLE_PRONUNCIATION_MISTAKE -> Quad(
                "Örnek: Olası Telaffuz Farkı (Test)",
                "Test verisinde harf çıkışının (mahreç) netleştirilebileceği örnek bir geri bildirim gösterilmektedir.",
                "Referans kayıttaki ilgili kelimeyi dinleyip yavaşça taklit etmeyi deneyin.",
                "Mahâricü'l-Hurûf"
            )
            FindingCategory.POTENTIAL_TAJWEED_MISTAKE -> Quad(
                "Örnek: Muhtemel Med Süresi (Test)",
                "Bu örnekte uzatma süresinin (Med) biraz kısa kaldığı varsayılmıştır; kesin tespit değildir.",
                "Uzatma harflerini iki hareke miktarı kadar sakin biçimde tutarak tekrar deneyin.",
                "Med Tabiî"
            )
            FindingCategory.UNCERTAIN_AUDIO -> Quad(
                "Örnek: Belirsiz Ses Bölümü (Test)",
                "Ses kalitesi net olmadığında sistem kesin hata bildirmez; bu örnek o durumu temsil eder.",
                "Daha net bir kayıt için mikrofona yaklaşıp bu bölümü yeniden okuyabilirsiniz.",
                null
            )
            FindingCategory.BACKGROUND_NOISE -> Quad(
                "Örnek: Arka Plan Gürültüsü (Test)",
                "Ortam sesinin yüksek olduğu senaryonun arayüz gösterimidir.",
                "Sessiz bir ortamda tekrar denerseniz daha sağlıklı geri bildirim alırsınız.",
                null
            )
            FindingCategory.INCOMPLETE_ANALYSIS -> Quad(
                "Örnek: Eksik Analiz (Test)",
                "Bölümün tamamen değerlendirilemediği durumun arayüz test örneğidir.",
                "Ayetin tamamını kesintisiz olarak tekrar okuyabilirsiniz.",
                null
            )
        }

        val summary = "[UI TEST] Harika gidiyorsunuz! ${ayahNum}. ayet için örnek geri bildirim eklendi."
        val finding = RecitationFinding(
            id = "mock_${request.segment.segmentIndex}_${UUID.randomUUID().toString().take(5)}",
            timestampSeconds = request.segment.startOffsetSeconds,
            surahNumber = ayah?.surahNumber ?: 1,
            ayahNumber = ayahNum,
            wordArabic = sampleWord,
            category = category,
            confidenceLabelTr = "UI Test (Simülasyon)",
            titleTr = title,
            explanationTr = explanation,
            correctionTipTr = tip,
            ruleNameTr = rule,
            sourceLabelTr = "UI Test / Mock Engine",
            isMockData = true
        )

        emit(TeacherStreamEvent.Chunk(summary))
        emit(TeacherStreamEvent.Completed(fullTextTr = summary, findings = listOf(finding)))
    }

    override fun generateGuidance(
        request: TeacherGuidanceRequest
    ): Flow<TeacherStreamEvent> = flow {
        emit(TeacherStreamEvent.Started)
        val ayahNum = request.activeAyah?.numberInSurah ?: 1
        val text = "[UI TEST] ${request.surahNameTr} Suresi $ayahNum. ayet için örnek rehberlik: " +
            "Maşallah, çok güzel gayret ediyorsunuz. Ayeti acele etmeden, harflerin hakkını vererek okuyabilirsiniz. " +
            "İsterseniz önce referans tilaveti dinleyip ardından bir kez daha tekrar edin."
        delay(250L)
        emit(TeacherStreamEvent.Chunk(text.take(text.length / 2)))
        delay(250L)
        emit(TeacherStreamEvent.Chunk(text))
        emit(TeacherStreamEvent.Completed(fullTextTr = text))
    }

    private data class Quad(
        val title: String,
        val explanation: String,
        val tip: String,
        val rule: String?
    )
}
