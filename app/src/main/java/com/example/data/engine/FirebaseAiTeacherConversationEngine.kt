package com.example.data.engine

import android.util.Log
import com.example.domain.engine.AITeacherConversationEngine
import com.example.domain.engine.TeacherGuidanceRequest
import com.example.domain.engine.TeacherSegmentAnalysisRequest
import com.example.domain.engine.TeacherStreamEvent
import com.example.domain.model.FindingCategory
import com.example.domain.model.RecitationFinding
import com.example.domain.model.WordAlignmentStatus
import com.example.domain.model.WordAssessment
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
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private const val TAG = "FirebaseAiTeacher"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_INLINE_AUDIO_BYTES = 18 * 1024 * 1024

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
Sen "Murshid AI" adlı uygulamanın uzman, sabırlı ve teşvik edici Kur'an-ı Kerîm öğretmenisin.
Tüm açıklamalarını net, anlaşılır ve saygılı bir TÜRKÇE ile yap.

GÖREVİN VE DOĞRULUK İLKELERİN:
1. Önce ses kaydında kullanıcının GERÇEKTEN okuduğu Arapça metni (heardTranscriptArabic) duyduğun gibi yazıya dök.
2. Ardından beklenen doğrulanmış Osmânî metindeki HER kelimeyi (1-bazlı indeks sırasıyla) karşılaştır:
   - Kelime doğru okunduysa: RECOGNIZED
   - Kelime tamamen atlandıysa: OMITTED
   - Kelime yerine başka bir kelime / yanlış hareke ile farklı okunduysa: WRONG_WORD
   - Kelime doğru ama telaffuz/harf çıkışı/tecvid (med, idğam, gunne, kalkale, ihfa) açısından dikkat gerekiyorsa: NEEDS_ATTENTION
   - Ses kesildi, gürültülü veya karar verilemiyorsa: UNCERTAIN
3. Kullanıcının yaptığı TÜM belirgin hataları findings dizisinde ayrı ayrı listele (sadece 1 hatayla sınırlama!). Her bulgu için mümkünse:
   - exact wordIndexInAyah (1-bazlı),
   - expectedWordArabic (Kur'an'daki doğru kelime),
   - heardWordArabic (kullanıcının okuduğu),
   - somut Türkçe açıklama ve adım adım düzeltme önerisi ver.
4. Eğer kullanıcı ayeti doğru okuduysa ve önemli bir hata yoksa:
   - isRecitationClear = true döndür,
   - findings dizisini boş bırak (veya tek bir CORRECT_RECITATION övgü öğesi ekle),
   - Zorla hata UYDURMA!
5. DÜRÜSTLÜK KURALI:
   - Ses zayıf, kesik veya gürültülüyse ASLA "kesin hata" bildirme; UNCERTAIN_AUDIO veya BACKGROUND_NOISE kullan.
   - Emin olmadığın tecvid gözlemlerini "muhtemel/öneri" (POTENTIAL_TAJWEED_MISTAKE) olarak işaretle.
   - Fetva uydurma, ayet metni üretme veya Kur'an dışı kaynak belirtme.
""".trimIndent()

internal data class ParsedRecitationReview(
    val isRecitationClear: Boolean,
    val heardTranscriptArabic: String?,
    val scorePercent: Int?,
    val summaryTr: String,
    val wordAssessments: List<WordAssessment>,
    val findings: List<RecitationFinding>
)

private data class ModelAttemptResult<T>(
    val value: T,
    val modelName: String
)

/**
 * Real Firebase AI Logic recitation error-detection & Turkish coaching engine.
 * Uses gemini-4-hydrogen (ThinkingLevel.LOW) with automatic split-timeout failover to
 * gemini-3.5-flash-lite (ThinkingLevel.MINIMAL) and reports the exact model that answered.
 */
class FirebaseAiTeacherConversationEngine : AITeacherConversationEngine {

    override val engineNameTr: String = "Firebase AI Logic (Gemini)"
    override val isMockEngine: Boolean = false

    private val sharedSystemInstruction by lazy {
        content("system") { text(TEACHER_SYSTEM_INSTRUCTION_TR) }
    }

    private val wordAssessmentSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "wordIndexInAyah" to Schema.integer("Ayet içindeki 1-bazlı kelime sırası"),
                "expectedWordArabic" to Schema.string("Doğrulanmış Kur'an metnindeki beklenen Arapça kelime"),
                "heardWordArabic" to Schema.string("Kayıtta duyulan Arapça kelime (atlandıysa boş)", nullable = true),
                "status" to Schema.enumeration(
                    values = listOf(
                        WordAlignmentStatus.RECOGNIZED.name,
                        WordAlignmentStatus.OMITTED.name,
                        WordAlignmentStatus.WRONG_WORD.name,
                        WordAlignmentStatus.NEEDS_ATTENTION.name,
                        WordAlignmentStatus.UNCERTAIN.name
                    ),
                    description = "Kelime bazlı değerlendirme durumu"
                ),
                "noteTr" to Schema.string("Kısa Türkçe not (varsa)", nullable = true)
            ),
            optionalProperties = listOf("heardWordArabic", "noteTr")
        )
    }

    private val findingSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "wordIndexInAyah" to Schema.integer("İlgili kelimenin ayet içindeki 1-bazlı sırası", nullable = true),
                "expectedWordArabic" to Schema.string("Beklenen doğru Arapça kelime", nullable = true),
                "heardWordArabic" to Schema.string("Kullanıcının okuduğu Arapça kelime", nullable = true),
                "category" to Schema.enumeration(
                    values = FindingCategory.entries.map { it.name },
                    description = "Bulgu kategorisi"
                ),
                "confidenceLabelTr" to Schema.string("Yüksek Güven / Orta Güven / Sınırlı Ses"),
                "titleTr" to Schema.string("Kısa ve anlaşılır hata veya öneri başlığı"),
                "explanationTr" to Schema.string("Hatayı nazikçe açıklayan Türkçe metin"),
                "correctionTipTr" to Schema.string("Nasıl doğru okunacağına dair pratik Türkçe ipucu"),
                "ruleNameTr" to Schema.string("İlgili Tecvid kuralı adı (varsa)", nullable = true)
            ),
            optionalProperties = listOf("wordIndexInAyah", "expectedWordArabic", "heardWordArabic", "ruleNameTr")
        )
    }

    private val segmentResponseSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "isRecitationClear" to Schema.boolean("Önemli bir hata yoksa true, hata/uyarı varsa false"),
                "heardTranscriptArabic" to Schema.string("Kayıtta gerçekten duyulan Arapça okuma", nullable = true),
                "overallScorePercent" to Schema.integer("0 ile 100 arasında tahmini doğruluk yüzdesi", nullable = true),
                "summaryTr" to Schema.string("Öğrenciye yönelik kısa, net ve teşvik edici Türkçe özet"),
                "wordAssessments" to Schema.array(
                    items = wordAssessmentSchema,
                    description = "Odaklanılan ayetin her kelimesi için durum değerlendirmesi"
                ),
                "findings" to Schema.array(
                    items = findingSchema,
                    description = "Tespit edilen tüm hata veya dikkat noktaları (doğru okumada boş bırakılabilir)"
                )
            ),
            optionalProperties = listOf("heardTranscriptArabic", "overallScorePercent")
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
                maxOutputTokens = 8192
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
    ): ModelAttemptResult<T> {
        try {
            val value = withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
            return ModelAttemptResult(value = value, modelName = PRIMARY_MODEL)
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
        val fallbackValue = withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
        return ModelAttemptResult(value = fallbackValue, modelName = FALLBACK_MODEL)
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
            emit(TeacherStreamEvent.Error("Ses kaydı izin verilen boyut sınırını (18 MB) aştı. Daha kısa bir ayet/pasaj deneyin."))
            return@flow
        }

        val targetAyah = request.activeAyah ?: request.expectedAyahs.firstOrNull()
        val numberedTargetWords = targetAyah?.wordsArabic
            ?.mapIndexed { idx, w -> "${idx + 1}: $w" }
            ?.joinToString(" | ")
            .orEmpty()

        val expectedTextBlock = request.expectedAyahs.joinToString("\n") { ayah ->
            "${ayah.surahNumber}:${ayah.numberInSurah} — ${ayah.textArabicUthmani}"
        }
        val promptText = buildString {
            appendLine("Sure: ${request.surahNameTr} (${targetAyah?.surahNumber ?: 1})")
            if (targetAyah != null) {
                appendLine("Odaklanılan ayet: ${targetAyah.surahNumber}:${targetAyah.numberInSurah}")
                appendLine("Numaralı kelimeler (1-bazlı wordIndexInAyah için kullan):")
                appendLine(numberedTargetWords)
            }
            appendLine("Tekrar modu: ${if (request.isRepeatingPassage) "Evet" else "Hayır"}")
            appendLine("Kayıt süresi: ${request.segment.durationMs} ms | Ort. ses seviyesi: ${String.format("%.1f", request.segment.rmsDecibels)} dB")
            appendLine("Doğrulanmış Kur'an metni (seçili aralık):")
            appendLine(expectedTextBlock)
            appendLine()
            appendLine("Görev: Ekteki WAV ses kaydını dikkatle dinle.")
            appendLine("1) Gerçekten duyduğun Arapça kelimeleri 'heardTranscriptArabic' alanına yaz.")
            appendLine("2) Numaralı kelimeleri tek tek 'wordAssessments' dizisinde değerlendir.")
            appendLine("3) Tüm gerçek hataları (atlama, yanlış kelime, hareke, belirgin telaffuz/tecvid) 'findings' dizisinde ayrı ayrı listele.")
            appendLine("4) Eğer okuma doğruysa 'isRecitationClear = true' yap ve hata uydurma.")
        }

        val promptContent = content {
            inlineData(bytes = wavBytes, mimeType = "audio/wav")
            text(promptText)
        }

        try {
            val attempt = runWithFallback(primarySegmentModel, fallbackSegmentModel) { model ->
                val accumulated = StringBuilder()
                model.generateContentStream(promptContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                    }
                }
                accumulated.toString()
            }

            if (attempt.value.isBlank()) {
                emit(TeacherStreamEvent.Error("Yapay zekâ boş bir yanıt döndürdü. Lütfen tekrar deneyin."))
                return@flow
            }

            val parsed = parseRecitationReviewJson(
                rawJson = attempt.value,
                segmentIndex = request.segment.segmentIndex,
                timestampSeconds = request.segment.startOffsetSeconds,
                surahNumber = targetAyah?.surahNumber ?: 1,
                ayahNumber = targetAyah?.numberInSurah ?: 1,
                expectedWords = targetAyah?.wordsArabic.orEmpty(),
                modelNameUsed = attempt.modelName
            )
            emit(TeacherStreamEvent.Chunk(parsed.summaryTr))
            emit(
                TeacherStreamEvent.Completed(
                    fullTextTr = parsed.summaryTr,
                    findings = parsed.findings,
                    wordAssessments = parsed.wordAssessments,
                    heardTranscriptArabic = parsed.heardTranscriptArabic,
                    scorePercent = parsed.scorePercent,
                    isRecitationClear = parsed.isRecitationClear,
                    modelNameUsed = attempt.modelName
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Audio segment review timed out", e)
            emit(TeacherStreamEvent.Error("Bağlantı zaman aşımına uğradı. İnternet bağlantınızı kontrol edip kaydı yeniden analiz edebilirsiniz."))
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
                f.expectedWordArabic?.let { appendLine("Beklenen kelime: $it") }
                f.heardWordArabic?.let { appendLine("Duyulan kelime: $it") }
                appendLine("Açıklama: ${f.explanationTr}")
            }
            if (!request.learnerQuestionTr.isNullOrBlank()) {
                appendLine("Öğrencinin sorusu: ${request.learnerQuestionTr}")
            } else {
                appendLine("Görev: Bu ayeti daha güzel ve doğru okumak için sade, teşvik edici, 3-4 cümlelik pratik bir çalışma önerisi ver.")
            }
            appendLine("Not: Kesin dini hüküm uydurma; doğrulanmamış Tecvid tespitlerini kesin hata gibi sunma.")
        }

        try {
            val attempt = runWithFallback(primaryGuidanceModel, fallbackGuidanceModel) { model ->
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

            if (attempt.value.isBlank()) {
                emit(TeacherStreamEvent.Error("Hoca rehberliği boş döndü. Lütfen tekrar deneyin."))
            } else {
                emit(
                    TeacherStreamEvent.Completed(
                        fullTextTr = attempt.value,
                        modelNameUsed = attempt.modelName
                    )
                )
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

    private fun mapFriendlyErrorTr(e: Exception): String {
        val msg = e.localizedMessage.orEmpty()
        return when {
            msg.contains("app check", ignoreCase = true) || msg.contains("403") ->
                "Firebase App Check doğrulaması başarısız oldu (403). Cihaz saatini ve release yapılandırmasını kontrol edin."
            msg.contains("network", ignoreCase = true) || msg.contains("unable to resolve host", ignoreCase = true) ->
                "İnternet bağlantısı kesildi. Bağlantı sağlandığında kaydı yeniden analiz edebilirsiniz."
            msg.contains("quota", ignoreCase = true) || msg.contains("429") ->
                "AI servis kullanım sınırına ulaşıldı. Lütfen biraz bekleyip tekrar deneyin."
            else -> "AI öğretmen yanıtı alınamadı: ${msg.ifBlank { "Bilinmeyen hata" }}"
        }
    }

    companion object {
        internal fun parseRecitationReviewJson(
            rawJson: String,
            segmentIndex: Int,
            timestampSeconds: Int,
            surahNumber: Int,
            ayahNumber: Int,
            expectedWords: List<String>,
            modelNameUsed: String
        ): ParsedRecitationReview {
            val obj = JSONObject(rawJson)
            val isClear = obj.optBoolean("isRecitationClear", false)
            val heardTranscript = obj.optString("heardTranscriptArabic")
                .takeIf { it.isNotBlank() && it != "null" }
            val scorePercent = if (obj.has("overallScorePercent") && !obj.isNull("overallScorePercent")) {
                obj.optInt("overallScorePercent").coerceIn(0, 100)
            } else {
                null
            }
            val summaryTr = obj.optString("summaryTr")
                .ifBlank {
                    if (isClear) "Maşallah, bu ayeti temiz ve akıcı okudunuz."
                    else "Ses bölümü incelendi. Aşağıdaki notlara göz atıp tekrar deneyebilirsiniz."
                }

            val wordAssessments = parseWordAssessments(obj.optJSONArray("wordAssessments"), expectedWords)
            val findings = parseFindings(
                array = obj.optJSONArray("findings"),
                segmentIndex = segmentIndex,
                timestampSeconds = timestampSeconds,
                surahNumber = surahNumber,
                ayahNumber = ayahNumber,
                modelNameUsed = modelNameUsed
            )

            return ParsedRecitationReview(
                isRecitationClear = isClear,
                heardTranscriptArabic = heardTranscript,
                scorePercent = scorePercent,
                summaryTr = summaryTr,
                wordAssessments = wordAssessments,
                findings = findings
            )
        }

        private fun parseWordAssessments(
            array: JSONArray?,
            expectedWords: List<String>
        ): List<WordAssessment> {
            if (array == null) return emptyList()
            val result = mutableListOf<WordAssessment>()
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val wordIdx = item.optInt("wordIndexInAyah", i + 1).coerceAtLeast(1)
                val expected = item.optString("expectedWordArabic")
                    .ifBlank { expectedWords.getOrNull(wordIdx - 1).orEmpty() }
                val heard = item.optString("heardWordArabic")
                    .takeIf { it.isNotBlank() && it != "null" }
                val rawStatus = item.optString("status", WordAlignmentStatus.UNCERTAIN.name)
                val status = WordAlignmentStatus.entries.firstOrNull { it.name == rawStatus }
                    ?: WordAlignmentStatus.UNCERTAIN
                val note = item.optString("noteTr")
                    .takeIf { it.isNotBlank() && it != "null" }

                result.add(
                    WordAssessment(
                        wordIndexInAyah = wordIdx,
                        expectedWordArabic = expected,
                        heardWordArabic = heard,
                        status = status,
                        noteTr = note
                    )
                )
            }
            return result
        }

        private fun parseFindings(
            array: JSONArray?,
            segmentIndex: Int,
            timestampSeconds: Int,
            surahNumber: Int,
            ayahNumber: Int,
            modelNameUsed: String
        ): List<RecitationFinding> {
            if (array == null) return emptyList()
            val result = mutableListOf<RecitationFinding>()
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val rawCategory = item.optString("category", FindingCategory.INCOMPLETE_ANALYSIS.name)
                val category = FindingCategory.entries.firstOrNull { it.name == rawCategory }
                    ?: FindingCategory.INCOMPLETE_ANALYSIS
                val wordIdx = if (item.has("wordIndexInAyah") && !item.isNull("wordIndexInAyah")) {
                    item.optInt("wordIndexInAyah").takeIf { it > 0 }
                } else null
                val expectedWord = item.optString("expectedWordArabic")
                    .takeIf { it.isNotBlank() && it != "null" }
                val heardWord = item.optString("heardWordArabic")
                    .takeIf { it.isNotBlank() && it != "null" }
                val confidenceTr = item.optString("confidenceLabelTr").ifBlank { "Orta Güven" }
                val titleTr = item.optString("titleTr").ifBlank { category.labelTr }
                val explanationTr = item.optString("explanationTr").ifBlank { titleTr }
                val correctionTipTr = item.optString("correctionTipTr")
                    .ifBlank { "Referans kâri sesini dinleyip kelimeyi yavaşça tekrar edebilirsiniz." }
                val ruleNameTr = item.optString("ruleNameTr")
                    .takeIf { it.isNotBlank() && it != "null" }

                result.add(
                    RecitationFinding(
                        id = "ai_${segmentIndex}_${i}_${UUID.randomUUID().toString().take(5)}",
                        timestampSeconds = timestampSeconds,
                        surahNumber = surahNumber,
                        ayahNumber = ayahNumber,
                        wordIndex = wordIdx,
                        wordArabic = expectedWord ?: heardWord,
                        expectedWordArabic = expectedWord,
                        heardWordArabic = heardWord,
                        category = category,
                        confidenceLabelTr = confidenceTr,
                        titleTr = titleTr,
                        explanationTr = explanationTr,
                        correctionTipTr = correctionTipTr,
                        ruleNameTr = ruleNameTr,
                        sourceLabelTr = "Firebase AI Logic ($modelNameUsed)",
                        isMockData = false
                    )
                )
            }
            return result
        }
    }
}
