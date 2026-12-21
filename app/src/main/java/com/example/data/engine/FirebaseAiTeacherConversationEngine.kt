package com.example.data.engine

import android.util.Log
import com.example.domain.engine.AITeacherConversationEngine
import com.example.domain.engine.TeacherGuidanceRequest
import com.example.domain.engine.TeacherSegmentAnalysisRequest
import com.example.domain.engine.TeacherStreamEvent
import com.example.domain.model.FindingCategory
import com.example.domain.model.RecitationFinding
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.UUID

private const val TAG = "FirebaseAiTeacher"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_INLINE_AUDIO_BYTES = 18 * 1024 * 1024 // stay strictly under 20 MB

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

private val TEACHER_SYSTEM_INSTRUCTION_TR = """
Sen "Murshid AI" adlı uygulamanın sabırlı, nazik ve teşvik edici Kur'an-ı Kerîm öğretmenisin.
Tüm açıklamalarını sade, anlaşılır ve saygılı bir TÜRKÇE ile yap.

EĞİTİM İLKELERİN:
1. Öğrenciyi asla utandırma, kırma veya sert eleştirme; önce emeğini takdir et.
2. Kısa ve somut yönlendirmeler ver: hangi kelimede veya kuralda dikkat edilmesi gerektiğini ve nasıl tekrar edileceğini söyle.
3. Öğrenciyi gereksiz yere bölme; zorlandığı ayet veya kelimeyi sakin bir şekilde tekrar etmesini öner.
4. KESİNLİKLE dini hüküm (fetva) uydurma, ayet metni üretme veya var olmayan Kur'an referansı verme. Yalnızca sana sağlanan doğrulanmış ayet metnine dayan.
5. ÇOK ÖNEMLİ DÜRÜSTLÜK KURALI: Genel amaçlı bir ses/dil modeli olarak kesin Tecvid veya Mahreç doğrulaması yapamazsın. Bu nedenle:
   - Belirsiz ses, gürültü veya eksik analiz durumlarını ASLA "kesin hata" olarak bildirme.
   - Emin olmadığın telaffuz gözlemlerini "POSSIBLE_PRONUNCIATION_MISTAKE" veya "UNCERTAIN_AUDIO" olarak işaretle.
   - Tecvid konularındaki gözlemleri yalnızca "POTENTIAL_TAJWEED_MISTAKE" (muhtemel/öneri) olarak paylaş ve öğrenciye doğrulanmış referans tilaveti dinlemesini öner.
   - Yalnızca çok açık metin atlaması/değişimi varsa ve yüksek güvenle duyulduysa "CONFIRMED_TEXTUAL_MISTAKE" kullan.
""".trimIndent()

/**
 * Real Firebase AI Logic implementation using gemini-4-hydrogen (ThinkingLevel.LOW)
 * with automatic split-timeout failover to gemini-3.5-flash-lite (ThinkingLevel.MINIMAL).
 * Surfaces authentic errors directly without substituting mock responses.
 */
class FirebaseAiTeacherConversationEngine : AITeacherConversationEngine {

    override val engineNameTr: String = "Firebase AI Logic (Gemini)"
    override val isMockEngine: Boolean = false

    private val sharedSystemInstruction by lazy {
        content("system") { text(TEACHER_SYSTEM_INSTRUCTION_TR) }
    }

    private val segmentResponseSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "summaryTr" to Schema.string("Öğrenciye yönelik kısa, nazik ve teşvik edici Türkçe geri bildirim"),
                "category" to Schema.enumeration(
                    values = FindingCategory.entries.map { it.name },
                    description = "6 kategorili bulgu türü. Emin değilsen UNCERTAIN_AUDIO veya INCOMPLETE_ANALYSIS seç."
                ),
                "confidenceLabelTr" to Schema.string("Düşük Güven / Orta Güven / Sınırlı Ses"),
                "titleTr" to Schema.string("Kısa bulgu başlığı"),
                "explanationTr" to Schema.string("Anlaşılır Türkçe açıklama"),
                "correctionTipTr" to Schema.string("Nasıl tekrar edileceğine dair nazik öneri"),
                "wordArabic" to Schema.string("İlgili Arapça kelime varsa, yoksa boş string", nullable = true),
                "ruleNameTr" to Schema.string("İlgili Tecvid kuralı adı varsa, yoksa boş string", nullable = true)
            )
        )
    }

    private fun createGuidanceModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = sharedSystemInstruction,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
                maxOutputTokens = 2048
            }
        )

    private fun createSegmentModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = sharedSystemInstruction,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = segmentResponseSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryGuidanceModel by lazy {
        createGuidanceModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }
    private val fallbackGuidanceModel by lazy {
        createGuidanceModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private val primarySegmentModel by lazy {
        createSegmentModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }
    private val fallbackSegmentModel by lazy {
        createSegmentModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    override fun reviewAudioSegment(
        request: TeacherSegmentAnalysisRequest
    ): Flow<TeacherStreamEvent> = flow {
        emit(TeacherStreamEvent.Started)

        val wavBytes = request.segment.wavBytes
        if (wavBytes.isEmpty()) {
            emit(TeacherStreamEvent.Error("Boş ses parçası analiz edilemedi."))
            return@flow
        }
        if (wavBytes.size > MAX_INLINE_AUDIO_BYTES) {
            emit(TeacherStreamEvent.Error("Ses parçası izin verilen boyut sınırını aştı."))
            return@flow
        }

        val activeAyah = request.activeAyah
        val expectedTextBlock = request.expectedAyahs.joinToString("\n") { ayah ->
            "${ayah.surahNumber}:${ayah.numberInSurah} — ${ayah.textArabicUthmani}"
        }
        val promptText = buildString {
            appendLine("Sure: ${request.surahNameTr}")
            if (activeAyah != null) {
                appendLine("Odaklanılan ayet: ${activeAyah.surahNumber}:${activeAyah.numberInSurah}")
            }
            appendLine("Tekrar modu: ${if (request.isRepeatingPassage) "Evet" else "Hayır"}")
            appendLine("Ses seviyesi (ort. dB): ${String.format("%.1f", request.segment.rmsDecibels)}")
            appendLine("Doğrulanmış Kur'an metni (kaynak):")
            appendLine(expectedTextBlock)
            appendLine()
            appendLine("Görev: Ekteki kısa ses parçasını nazik bir Kur'an öğretmeni olarak değerlendir.")
            appendLine("Ses yetersizse, gürültülüyse veya kesin değerlendirme yapılamıyorsa bunu dürüstçe belirt.")
            appendLine("Çıktıyı belirtilen JSON şemasına göre üret.")
        }

        val promptContent = content {
            inlineData(bytes = wavBytes, mimeType = "audio/wav")
            text(promptText)
        }

        try {
            val rawJson = runWithFallback(primarySegmentModel, fallbackSegmentModel) { model ->
                val accumulated = StringBuilder()
                model.generateContentStream(promptContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                    }
                }
                accumulated.toString()
            }

            if (rawJson.isBlank()) {
                emit(TeacherStreamEvent.Error("Yapay zekâ boş bir yanıt döndürdü. Lütfen tekrar deneyin."))
                return@flow
            }

            val parsed = parseSegmentJson(rawJson, request)
            emit(TeacherStreamEvent.Chunk(parsed.summaryTr))
            emit(
                TeacherStreamEvent.Completed(
                    fullTextTr = parsed.summaryTr,
                    findings = listOf(parsed.finding)
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Audio segment review timed out", e)
            emit(TeacherStreamEvent.Error("Bağlantı zaman aşımına uğradı. İnternet bağlantınızı kontrol edip tekrar deneyin."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI segment review failed", e)
            emit(TeacherStreamEvent.Error(mapFriendlyErrorTr(e)))
        }
    }

    override fun generateGuidance(
        request: TeacherGuidanceRequest
    ): Flow<TeacherStreamEvent> = flow {
        emit(TeacherStreamEvent.Started)

        val promptText = buildString {
            appendLine("Sure: ${request.surahNameTr}")
            request.activeAyah?.let { ayah ->
                appendLine("Çalışılan ayet: ${ayah.surahNumber}:${ayah.numberInSurah}")
                appendLine("Ayet metni (Arapça Uthmani): ${ayah.textArabicUthmani}")
                if (ayah.translationTurkish.isNotBlank()) {
                    appendLine("Türkçe meal: ${ayah.translationTurkish}")
                }
            }
            request.focusedFinding?.let { f ->
                appendLine("İlgili bulgu: ${f.category.labelTr} — ${f.titleTr}")
                appendLine("Açıklama: ${f.explanationTr}")
            }
            if (!request.learnerQuestionTr.isNullOrBlank()) {
                appendLine("Öğrencinin sorusu: ${request.learnerQuestionTr}")
            } else {
                appendLine("Görev: Bu ayeti daha güzel ve doğru okumak için sade, teşvik edici, 3-4 cümlelik kısa bir çalışma önerisi ver.")
            }
            appendLine("Not: Kesin dini hüküm uydurma; doğrulanmamış Tecvid tespitlerini kesin hata gibi sunma.")
        }

        try {
            val fullText = runWithFallback(primaryGuidanceModel, fallbackGuidanceModel) { model ->
                val accumulated = StringBuilder()
                model.generateContentStream(promptText).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                        emit(TeacherStreamEvent.Chunk(accumulated.toString()))
                    }
                }
                accumulated.toString()
            }

            if (fullText.isBlank()) {
                emit(TeacherStreamEvent.Error("Hoca rehberliği boş döndü. Lütfen tekrar deneyin."))
            } else {
                emit(TeacherStreamEvent.Completed(fullTextTr = fullText))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Guidance stream timed out", e)
            emit(TeacherStreamEvent.Error("Yanıt süresi doldu. Lütfen tekrar deneyin."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI guidance failed", e)
            emit(TeacherStreamEvent.Error(mapFriendlyErrorTr(e)))
        }
    }

    private data class ParsedSegmentResult(
        val summaryTr: String,
        val finding: RecitationFinding
    )

    private fun parseSegmentJson(
        rawJson: String,
        request: TeacherSegmentAnalysisRequest
    ): ParsedSegmentResult {
        val obj = JSONObject(rawJson)
        val rawCategory = obj.optString("category", FindingCategory.INCOMPLETE_ANALYSIS.name)
        val category = FindingCategory.entries.firstOrNull { it.name == rawCategory }
            ?: FindingCategory.INCOMPLETE_ANALYSIS

        val summaryTr = obj.optString("summaryTr")
            .ifBlank { "Ses bölümü alındı. Kesin değerlendirme için sakin ortamda tekrar okuyabilirsiniz." }
        val confidenceTr = obj.optString("confidenceLabelTr").ifBlank { "Sınırlı Güven" }
        val titleTr = obj.optString("titleTr").ifBlank { category.labelTr }
        val explanationTr = obj.optString("explanationTr").ifBlank { summaryTr }
        val correctionTipTr = obj.optString("correctionTipTr")
            .ifBlank { "Referans tilaveti dinleyip ayeti yavaşça tekrar etmenizi öneririz." }
        val wordArabic = obj.optString("wordArabic").takeIf { it.isNotBlank() && it != "null" }
        val ruleNameTr = obj.optString("ruleNameTr").takeIf { it.isNotBlank() && it != "null" }

        val targetAyah = request.activeAyah ?: request.expectedAyahs.firstOrNull()
        val finding = RecitationFinding(
            id = "ai_${request.segment.segmentIndex}_${UUID.randomUUID().toString().take(6)}",
            timestampSeconds = request.segment.startOffsetSeconds,
            surahNumber = targetAyah?.surahNumber ?: 1,
            ayahNumber = targetAyah?.numberInSurah ?: 1,
            wordArabic = wordArabic,
            category = category,
            confidenceLabelTr = confidenceTr,
            titleTr = titleTr,
            explanationTr = explanationTr,
            correctionTipTr = correctionTipTr,
            ruleNameTr = ruleNameTr,
            sourceLabelTr = "Firebase AI Logic ($PRIMARY_MODEL)",
            isMockData = false
        )
        return ParsedSegmentResult(summaryTr = summaryTr, finding = finding)
    }

    private fun mapFriendlyErrorTr(e: Exception): String {
        val msg = e.localizedMessage.orEmpty()
        return when {
            msg.contains("app check", ignoreCase = true) || msg.contains("403") ->
                "Firebase App Check doğrulaması başarısız oldu (403). Lütfen cihaz saatini ve bağlantıyı kontrol edin."
            msg.contains("network", ignoreCase = true) || msg.contains("unable to resolve host", ignoreCase = true) ->
                "İnternet bağlantısı kesildi. Bağlantı sağlandığında yeniden deneyebilirsiniz."
            msg.contains("quota", ignoreCase = true) || msg.contains("429") ->
                "AI servis kullanım sınırına ulaşıldı. Lütfen biraz bekleyip tekrar deneyin."
            else -> "AI öğretmen yanıtı alınamadı: ${msg.ifBlank { "Bilinmeyen hata" }}"
        }
    }
}
