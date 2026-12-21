package com.example.data.importer

import android.content.Context
import androidx.room.withTransaction
import com.example.data.local.MurshidDatabase
import com.example.data.local.TurkishSurahMetadata
import com.example.data.local.entity.AyahEntity
import com.example.data.local.entity.DatasetMetadataEntity
import com.example.data.local.entity.QuranWordEntity
import com.example.data.local.entity.RecitationReferenceEntity
import com.example.data.local.entity.SurahEntity
import com.example.data.local.entity.TajweedAnnotationEntity
import com.example.data.local.entity.TajweedRuleEntity
import com.example.data.repository.TajweedCurriculumDataSource
import com.example.domain.model.DataResult
import com.example.domain.model.DatasetImportSummary
import com.example.domain.model.QuranConstants
import com.example.domain.model.RecitationImportSummary
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Transactional importer loading verified Quran text, word-level indexing,
 * recitation audio metadata, and Tajweed rule/annotation JSON datasets into Room.
 */
class JsonQuranDatasetImporter(
    private val context: Context,
    private val database: MurshidDatabase,
    private val moshi: Moshi
) {
    private val datasetAdapter = moshi.adapter(QuranDatasetJsonDto::class.java)
    private val recitationAdapter = moshi.adapter(RecitationDatasetJsonDto::class.java)
    private val annotationAdapter = moshi.adapter(TajweedAnnotationDatasetJsonDto::class.java)

    suspend fun seedCanonicalTajweedRules() = withContext(Dispatchers.IO) {
        val rules = TajweedCurriculumDataSource.allTopics.map { topic ->
            TajweedRuleEntity(
                ruleCode = topic.id,
                ruleNameTr = topic.titleTr,
                ruleNameArabic = topic.subtitleArabic,
                categoryName = topic.category.name,
                shortDescriptionTr = topic.shortDescriptionTr,
                verifiedSource = "Klasik Kıraat ve Tecvid Esasları (Müfredat)",
                isCanonicalRule = true
            )
        }
        database.quranDao().insertTajweedRules(rules)
    }

    suspend fun importBundledTestDataset(): DataResult<DatasetImportSummary> =
        withContext(Dispatchers.IO) {
            try {
                val quranJson = context.assets
                    .open("datasets/fatiha_verified_test_dataset.json")
                    .bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }
                val datasetResult = importQuranDatasetJson(quranJson)
                if (datasetResult is DataResult.Success) {
                    val recJson = context.assets
                        .open("datasets/fatiha_recitation_reference_test.json")
                        .bufferedReader(Charsets.UTF_8)
                        .use { it.readText() }
                    importRecitationMetadataJson(recJson)
                }
                datasetResult
            } catch (e: Exception) {
                DataResult.Error(
                    messageTr = "Test veri seti okunamadı: ${e.localizedMessage ?: "Bilinmeyen hata"}",
                    cause = e
                )
            }
        }

    suspend fun importQuranDatasetJson(rawJson: String): DataResult<DatasetImportSummary> =
        withContext(Dispatchers.IO) {
            try {
                val dto = datasetAdapter.fromJson(rawJson)
                    ?: return@withContext DataResult.Error("JSON veri seti ayrıştırılamadı.")

                if (dto.surahs.isEmpty()) {
                    return@withContext DataResult.Error("Veri seti içinde sure bulunamadı.")
                }

                val warnings = mutableListOf<String>()
                val surahEntities = mutableListOf<SurahEntity>()
                val ayahEntities = mutableListOf<AyahEntity>()
                val wordEntities = mutableListOf<QuranWordEntity>()
                val seenGlobalNumbers = mutableSetOf<Int>()
                var globalWordCounter = 1

                for (surahDto in dto.surahs.sortedBy { it.number }) {
                    if (surahDto.number !in 1..QuranConstants.TOTAL_SURAHS) {
                        return@withContext DataResult.Error("Geçersiz sure numarası: ${surahDto.number}")
                    }
                    if (!QuranTextIndexer.isValidArabicQuranText(surahDto.nameArabic)) {
                        return@withContext DataResult.Error("Sure Arapça adı geçersiz: ${surahDto.number}")
                    }
                    if (surahDto.ayahs.size != surahDto.ayahCount) {
                        return@withContext DataResult.Error(
                            "${surahDto.number}. surede beklenen ayet sayısı (${surahDto.ayahCount}) ile gelen sayı (${surahDto.ayahs.size}) uyuşmuyor."
                        )
                    }

                    val sortedAyahs = surahDto.ayahs.sortedBy { it.numberInSurah }
                    sortedAyahs.forEachIndexed { idx, ayahDto ->
                        val expectedAyahNo = idx + 1
                        if (ayahDto.numberInSurah != expectedAyahNo) {
                            return@withContext DataResult.Error(
                                "${surahDto.number}. surede ayet sıralaması hatalı (beklenen: $expectedAyahNo, gelen: ${ayahDto.numberInSurah})."
                            )
                        }
                        if (!seenGlobalNumbers.add(ayahDto.globalNumber)) {
                            return@withContext DataResult.Error(
                                "Tekrarlanan genel ayet numarası tespit edildi: ${ayahDto.globalNumber}"
                            )
                        }
                        if (!QuranTextIndexer.isValidArabicQuranText(ayahDto.textArabicUthmani)) {
                            return@withContext DataResult.Error(
                                "${surahDto.number}:${ayahDto.numberInSurah} ayetinin Arapça metni doğrulanamadı."
                            )
                        }
                        if (!QuranTextIndexer.containsDiacritics(ayahDto.textArabicUthmani)) {
                            warnings.add("${surahDto.number}:${ayahDto.numberInSurah} ayetinde hareke/diakritik işareti tespit edilmedi.")
                        }

                        val hizbNum = ayahDto.hizbNumber ?: ayahDto.hizbQuarter?.let { ((it - 1) / 4) + 1 }
                        ayahEntities.add(
                            AyahEntity(
                                globalNumber = ayahDto.globalNumber,
                                surahNumber = surahDto.number,
                                numberInSurah = ayahDto.numberInSurah,
                                textArabicUthmani = ayahDto.textArabicUthmani,
                                translationTurkish = ayahDto.translationTurkish,
                                audioUrl = null,
                                juzNumber = ayahDto.juz,
                                hizbQuarterNumber = ayahDto.hizbQuarter,
                                hizbNumber = hizbNum,
                                pageNumber = ayahDto.page
                            )
                        )

                        val wordsForAyah = if (!ayahDto.words.isNullOrEmpty()) {
                            ayahDto.words.sortedBy { it.wordIndex }.map { w ->
                                if (w.charStartInAyah < 0 ||
                                    w.charEndInAyah > ayahDto.textArabicUthmani.length ||
                                    w.charStartInAyah >= w.charEndInAyah
                                ) {
                                    return@withContext DataResult.Error(
                                        "${surahDto.number}:${ayahDto.numberInSurah} kelime ${w.wordIndex} karakter aralığı geçersiz."
                                    )
                                }
                                QuranWordEntity(
                                    globalWordIndex = globalWordCounter++,
                                    surahNumber = surahDto.number,
                                    ayahNumber = ayahDto.numberInSurah,
                                    wordIndex = w.wordIndex,
                                    textArabicUthmani = w.textArabicUthmani,
                                    charStartInAyah = w.charStartInAyah,
                                    charEndInAyah = w.charEndInAyah
                                )
                            }
                        } else {
                            val indexed = QuranTextIndexer.indexWords(
                                surahNumber = surahDto.number,
                                ayahNumber = ayahDto.numberInSurah,
                                textArabicUthmani = ayahDto.textArabicUthmani,
                                startingGlobalWordIndex = globalWordCounter
                            )
                            globalWordCounter += indexed.size
                            indexed
                        }
                        wordEntities.addAll(wordsForAyah)
                    }

                    surahEntities.add(
                        SurahEntity(
                            number = surahDto.number,
                            nameArabic = surahDto.nameArabic,
                            nameTurkish = TurkishSurahMetadata.turkishName(surahDto.number, surahDto.nameTurkish),
                            nameTransliteration = surahDto.nameTransliteration,
                            meaningTurkish = TurkishSurahMetadata.turkishMeaning(surahDto.number, surahDto.meaningTurkish),
                            revelationType = surahDto.revelationType,
                            ayahCount = surahDto.ayahCount,
                            startJuz = surahDto.startJuz
                        )
                    )
                }

                val isActuallyComplete =
                    surahEntities.size == QuranConstants.TOTAL_SURAHS &&
                        ayahEntities.size == QuranConstants.TOTAL_AYAHS &&
                        !dto.isTestDataset

                val finalIsTest = !isActuallyComplete
                if (finalIsTest) {
                    warnings.add("Kısmi veri seti: ${surahEntities.size} / ${QuranConstants.TOTAL_SURAHS} sure, ${ayahEntities.size} / ${QuranConstants.TOTAL_AYAHS} ayet yüklendi. Tam Kur'an veritabanı değildir.")
                }

                database.withTransaction {
                    val dao = database.quranDao()
                    dao.insertSurahs(surahEntities)
                    dao.insertAyahs(ayahEntities)
                    for (s in surahEntities) {
                        dao.deleteWordsForSurah(s.number)
                    }
                    dao.insertWords(wordEntities)
                    dao.upsertDatasetMetadata(
                        DatasetMetadataEntity(
                            id = 1,
                            datasetId = dto.datasetId,
                            datasetLabelTr = dto.datasetLabelTr,
                            sourceName = dto.sourceName,
                            isTestDataset = finalIsTest,
                            lastImportedAtMillis = System.currentTimeMillis()
                        )
                    )
                }

                DataResult.Success(
                    DatasetImportSummary(
                        datasetLabelTr = dto.datasetLabelTr,
                        importedSurahCount = surahEntities.size,
                        importedAyahCount = ayahEntities.size,
                        importedWordCount = wordEntities.size,
                        isTestDataset = finalIsTest,
                        warningsTr = warnings
                    )
                )
            } catch (e: Exception) {
                DataResult.Error(
                    messageTr = "Kur'an JSON veri seti içe aktarılamadı: ${e.localizedMessage ?: "Bilinmeyen hata"}",
                    cause = e
                )
            }
        }

    suspend fun importRecitationMetadataJson(rawJson: String): DataResult<RecitationImportSummary> =
        withContext(Dispatchers.IO) {
            try {
                val dto = recitationAdapter.fromJson(rawJson)
                    ?: return@withContext DataResult.Error("Tilavet metadata JSON ayrıştırılamadı.")

                val validRefs = mutableListOf<RecitationReferenceEntity>()
                var skipped = 0
                database.withTransaction {
                    val dao = database.quranDao()
                    for (item in dto.items) {
                        val existingAyah = dao.getAyah(item.surahNumber, item.ayahNumber)
                        if (existingAyah == null || item.audioUri.isBlank()) {
                            skipped++
                            continue
                        }
                        validRefs.add(
                            RecitationReferenceEntity(
                                reciterId = dto.reciterId,
                                reciterNameTr = dto.reciterNameTr,
                                surahNumber = item.surahNumber,
                                ayahNumber = item.ayahNumber,
                                audioUri = item.audioUri.replace("http://", "https://"),
                                isLocalFile = item.isLocalFile,
                                durationMs = item.durationMs,
                                bitrateKbps = item.bitrateKbps,
                                sourceLabel = dto.sourceLabel
                            )
                        )
                    }
                    if (validRefs.isNotEmpty()) {
                        dao.insertRecitationReferences(validRefs)
                    }
                }
                DataResult.Success(
                    RecitationImportSummary(
                        reciterNameTr = dto.reciterNameTr,
                        importedReferenceCount = validRefs.size,
                        skippedCount = skipped
                    )
                )
            } catch (e: Exception) {
                DataResult.Error(
                    messageTr = "Tilavet ses bilgileri içe aktarılamadı: ${e.localizedMessage ?: "Bilinmeyen hata"}",
                    cause = e
                )
            }
        }

    suspend fun importTajweedAnnotationsJson(rawJson: String): DataResult<Int> =
        withContext(Dispatchers.IO) {
            try {
                val dto = annotationAdapter.fromJson(rawJson)
                    ?: return@withContext DataResult.Error("Tecvid açıklama JSON ayrıştırılamadı.")

                seedCanonicalTajweedRules()

                val entities = mutableListOf<TajweedAnnotationEntity>()
                val validationError: String? = database.withTransaction {
                    val dao = database.quranDao()
                    for (item in dto.annotations) {
                        val words = dao.getWordsForAyahOnce(item.surahNumber, item.ayahNumber)
                        val targetWord = words.firstOrNull { it.wordIndex == item.wordIndex }
                            ?: return@withTransaction "Hedef kelime bulunamadı: ${item.surahNumber}:${item.ayahNumber}#${item.wordIndex}"
                        if (item.charStart < 0 || item.charEnd > targetWord.textArabicUthmani.length || item.charStart >= item.charEnd) {
                            return@withTransaction "Geçersiz karakter aralığı: ${item.surahNumber}:${item.ayahNumber}#${item.wordIndex}"
                        }
                        entities.add(
                            TajweedAnnotationEntity(
                                surahNumber = item.surahNumber,
                                ayahNumber = item.ayahNumber,
                                wordIndex = item.wordIndex,
                                charStart = item.charStart,
                                charEnd = item.charEnd,
                                ruleCode = item.ruleCode,
                                sourceName = dto.sourceName,
                                isVerified = dto.isVerified,
                                verificationNoteTr = if (!dto.isVerified) {
                                    dto.verificationNoteTr ?: "Doğrulanmamış açıklama — uzman/kıraat kaynağı onayı bekleniyor."
                                } else dto.verificationNoteTr
                            )
                        )
                    }
                    dao.insertTajweedAnnotations(entities)
                    null
                }
                if (validationError != null) {
                    DataResult.Error(validationError)
                } else {
                    DataResult.Success(entities.size)
                }
            } catch (e: Exception) {
                DataResult.Error(
                    messageTr = "Tecvid açıklamaları içe aktarılamadı: ${e.localizedMessage ?: "Bilinmeyen hata"}",
                    cause = e
                )
            }
        }
}
