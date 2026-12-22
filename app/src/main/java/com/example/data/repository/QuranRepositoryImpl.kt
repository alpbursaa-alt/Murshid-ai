package com.example.data.repository

import com.example.data.importer.JsonQuranDatasetImporter
import com.example.data.importer.QuranTextIndexer
import com.example.data.local.TurkishSurahMetadata
import com.example.data.local.dao.QuranDao
import com.example.data.local.entity.AyahEntity
import com.example.data.local.entity.QuranWordEntity
import com.example.data.local.entity.RecitationReferenceEntity
import com.example.data.local.entity.SurahEntity
import com.example.data.local.entity.TajweedAnnotationEntity
import com.example.data.local.entity.UserBookmarkEntity
import com.example.data.remote.AlQuranApiService
import com.example.domain.model.Ayah
import com.example.domain.model.DataResult
import com.example.domain.model.DatasetImportSummary
import com.example.domain.model.QuranConstants
import com.example.domain.model.QuranDatabaseStatus
import com.example.domain.model.QuranWord
import com.example.domain.model.ReadingBookmark
import com.example.domain.model.RecitationImportSummary
import com.example.domain.model.RecitationReference
import com.example.domain.model.Surah
import com.example.domain.model.TajweedAnnotation
import com.example.domain.repository.QuranRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class QuranRepositoryImpl(
    private val quranDao: QuranDao,
    private val apiService: AlQuranApiService,
    private val datasetImporter: JsonQuranDatasetImporter
) : QuranRepository {

    private val vakfiRefreshedSurahs = java.util.Collections.synchronizedSet(mutableSetOf<Int>())

    override fun observeSurahs(): Flow<List<Surah>> =
        quranDao.observeSurahs().map { entities -> entities.map { it.toDomain() } }

    override suspend fun refreshSurahs(force: Boolean): DataResult<List<Surah>> =
        withContext(Dispatchers.IO) {
            try {
                datasetImporter.seedCanonicalTajweedRules()
                if (!force && quranDao.getSurahCount() >= QuranConstants.TOTAL_SURAHS) {
                    return@withContext DataResult.Success(emptyList(), isFromCache = true)
                }
                val response = apiService.getSurahList()
                val entities = response.data.map { dto ->
                    SurahEntity(
                        number = dto.number,
                        nameArabic = dto.name,
                        nameTurkish = TurkishSurahMetadata.turkishName(dto.number, dto.englishName),
                        nameTransliteration = dto.englishName,
                        meaningTurkish = TurkishSurahMetadata.turkishMeaning(dto.number, dto.englishNameTranslation),
                        revelationType = dto.revelationType,
                        ayahCount = dto.numberOfAyahs,
                        startJuz = 1
                    )
                }
                quranDao.insertSurahs(entities)
                DataResult.Success(entities.map { it.toDomain() }, isFromCache = false)
            } catch (e: Exception) {
                DataResult.Error(
                    messageTr = "Sure listesi şu anda alınamadı. İnternet bağlantınızı kontrol edebilir veya Fâtiha test veri setini içe aktarabilirsiniz.",
                    cause = e
                )
            }
        }

    override fun observeAyahs(surahNumber: Int): Flow<List<Ayah>> =
        quranDao.observeAyahs(surahNumber).map { list -> list.map { it.toDomain() } }

    override suspend fun loadSurahAyahs(
        surahNumber: Int,
        forceRefresh: Boolean
    ): DataResult<List<Ayah>> = withContext(Dispatchers.IO) {
        try {
            val cached = quranDao.getAyahsOnce(surahNumber)
            val meta = quranDao.getDatasetMetadata()
            val hasPerAyahMeal = meta?.sourceName?.contains("tr.vakfi") == true ||
                surahNumber in vakfiRefreshedSurahs
            if (!forceRefresh && cached.isNotEmpty() && (hasPerAyahMeal || surahNumber == 1)) {
                return@withContext DataResult.Success(cached.map { it.toDomain() }, isFromCache = true)
            }

            val response = apiService.getSurahWithEditions(surahNumber)
            val editions = response.data
            if (editions.size < 3) {
                return@withContext DataResult.Error("Sure verileri eksik döndü. Lütfen tekrar deneyin.")
            }

            val uthmaniAyahs = editions[0].ayahs
            val turkishAyahs = editions[1].ayahs.associateBy { it.numberInSurah }
            val audioAyahs = editions[2].ayahs.associateBy { it.numberInSurah }

            val surahMeta = editions[0]
            if (quranDao.getSurahCount() < surahNumber) {
                quranDao.insertSurahs(
                    listOf(
                        SurahEntity(
                            number = surahMeta.number,
                            nameArabic = surahMeta.name,
                            nameTurkish = TurkishSurahMetadata.turkishName(surahMeta.number, surahMeta.englishName),
                            nameTransliteration = surahMeta.englishName,
                            meaningTurkish = TurkishSurahMetadata.turkishMeaning(surahMeta.number, surahMeta.englishName),
                            revelationType = surahMeta.revelationType,
                            ayahCount = surahMeta.numberOfAyahs,
                            startJuz = uthmaniAyahs.firstOrNull()?.juz ?: 1
                        )
                    )
                )
            }

            val ayahEntities = mutableListOf<AyahEntity>()
            val wordEntities = mutableListOf<QuranWordEntity>()
            val refEntities = mutableListOf<RecitationReferenceEntity>()
            var globalWordCounter = quranDao.getWordCount() + 1

            for (arabicDto in uthmaniAyahs) {
                val trText = turkishAyahs[arabicDto.numberInSurah]?.text.orEmpty()
                val audioUrl = audioAyahs[arabicDto.numberInSurah]?.audio
                    ?.replace("http://", "https://")
                val hizbQuarter = arabicDto.hizbQuarter
                val hizbNum = hizbQuarter?.let { ((it - 1) / 4) + 1 }

                ayahEntities.add(
                    AyahEntity(
                        globalNumber = arabicDto.number,
                        surahNumber = surahNumber,
                        numberInSurah = arabicDto.numberInSurah,
                        textArabicUthmani = arabicDto.text,
                        translationTurkish = trText,
                        audioUrl = audioUrl,
                        juzNumber = arabicDto.juz,
                        hizbQuarterNumber = hizbQuarter,
                        hizbNumber = hizbNum,
                        pageNumber = arabicDto.page
                    )
                )

                val words = QuranTextIndexer.indexWords(
                    surahNumber = surahNumber,
                    ayahNumber = arabicDto.numberInSurah,
                    textArabicUthmani = arabicDto.text,
                    startingGlobalWordIndex = globalWordCounter
                )
                globalWordCounter += words.size
                wordEntities.addAll(words)

                if (!audioUrl.isNullOrBlank()) {
                    refEntities.add(
                        RecitationReferenceEntity(
                            reciterId = "ar.alafasy",
                            reciterNameTr = "Mişârî Râşid el-Afâsî",
                            surahNumber = surahNumber,
                            ayahNumber = arabicDto.numberInSurah,
                            audioUri = audioUrl,
                            isLocalFile = false,
                            sourceLabel = "Islamic Network CDN (Al Quran Cloud)"
                        )
                    )
                }
            }

            quranDao.insertAyahs(ayahEntities)
            quranDao.deleteWordsForSurah(surahNumber)
            quranDao.insertWords(wordEntities)
            if (refEntities.isNotEmpty()) {
                quranDao.insertRecitationReferences(refEntities)
            }
            vakfiRefreshedSurahs.add(surahNumber)
            DataResult.Success(ayahEntities.map { it.toDomain() }, isFromCache = false)
        } catch (e: Exception) {
            val fallback = quranDao.getAyahsOnce(surahNumber)
            if (fallback.isNotEmpty()) {
                DataResult.Success(fallback.map { it.toDomain() }, isFromCache = true)
            } else {
                DataResult.Error(
                    messageTr = "Ayetler yüklenemedi. İnternet bağlantınızı kontrol edin veya Fâtiha test veri setini içe aktarın.",
                    cause = e
                )
            }
        }
    }

    override fun observeWordsForAyah(surahNumber: Int, ayahNumber: Int): Flow<List<QuranWord>> =
        quranDao.observeWordsForAyah(surahNumber, ayahNumber).map { list ->
            list.map {
                QuranWord(
                    surahNumber = it.surahNumber,
                    ayahNumber = it.ayahNumber,
                    wordIndex = it.wordIndex,
                    globalWordIndex = it.globalWordIndex,
                    textArabicUthmani = it.textArabicUthmani,
                    charStartInAyah = it.charStartInAyah,
                    charEndInAyah = it.charEndInAyah
                )
            }
        }

    override fun observeTajweedAnnotationsForAyah(
        surahNumber: Int,
        ayahNumber: Int
    ): Flow<List<TajweedAnnotation>> = combine(
        quranDao.observeAnnotationsForAyah(surahNumber, ayahNumber),
        quranDao.observeTajweedRules()
    ) { annotations, rules ->
        val ruleMap = rules.associateBy { it.ruleCode }
        annotations.map { entity ->
            entity.toDomain(ruleMap[entity.ruleCode]?.ruleNameTr ?: entity.ruleCode)
        }
    }

    override fun observeRecitationReferencesForSurah(surahNumber: Int): Flow<List<RecitationReference>> =
        quranDao.observeRecitationReferencesForSurah(surahNumber).map { list ->
            list.map {
                RecitationReference(
                    id = it.id,
                    reciterId = it.reciterId,
                    reciterNameTr = it.reciterNameTr,
                    surahNumber = it.surahNumber,
                    ayahNumber = it.ayahNumber,
                    audioUri = it.audioUri,
                    isLocalFile = it.isLocalFile,
                    durationMs = it.durationMs,
                    bitrateKbps = it.bitrateKbps,
                    sourceLabel = it.sourceLabel
                )
            }
        }

    override fun observeDatabaseStatus(): Flow<QuranDatabaseStatus> = combine(
        combine(
            quranDao.observeSurahCount(),
            quranDao.observeAyahCount(),
            quranDao.observeWordCount()
        ) { s, a, w -> Triple(s, a, w) },
        combine(
            quranDao.observeRecitationReferenceCount(),
            quranDao.observeTajweedRuleCount(),
            quranDao.observeAnnotationCount(),
            quranDao.observeVerifiedAnnotationCount()
        ) { r, tr, an, va -> listOf(r, tr, an, va) },
        quranDao.observeDatasetMetadata()
    ) { (surahCount, ayahCount, wordCount), counts, meta ->
        val isComplete = surahCount == QuranConstants.TOTAL_SURAHS &&
            ayahCount == QuranConstants.TOTAL_AYAHS &&
            (meta?.isTestDataset != true)
        QuranDatabaseStatus(
            loadedSurahCount = surahCount,
            loadedAyahCount = ayahCount,
            loadedWordCount = wordCount,
            loadedRecitationRefCount = counts[0],
            loadedTajweedRuleCount = counts[1],
            loadedAnnotationCount = counts[2],
            verifiedAnnotationCount = counts[3],
            datasetLabelTr = meta?.datasetLabelTr ?: when {
                ayahCount == 0 -> "Henüz veri seti yüklenmedi"
                isComplete -> "Tam Kur'an Veritabanı"
                else -> "Kısmi / Önbelleğe Alınmış Veri ($surahCount sure, $ayahCount ayet)"
            },
            isTestSubset = !isComplete,
            lastImportedAtMillis = meta?.lastImportedAtMillis
        )
    }

    override fun observeCachedSurahNumbers(): Flow<Set<Int>> =
        quranDao.observeCachedSurahNumbers().map { it.toSet() }

    override suspend fun downloadAllSurahsForOffline(
        onProgress: (com.example.domain.model.BulkDownloadState) -> Unit
    ): com.example.domain.model.BulkDownloadState = withContext(Dispatchers.IO) {
        val total = QuranConstants.TOTAL_SURAHS
        val existingMeta = try {
            refreshSurahs(force = false)
            quranDao.getSurahCount()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            0
        }

        val alreadyCached = quranDao.getCachedSurahNumbersOnce().toMutableSet()
        var downloadedCount = 0
        var skippedCount = 0
        val failedSurahs = mutableListOf<Int>()

        for (surahNum in 1..total) {
            kotlinx.coroutines.currentCoroutineContext().let {
                if (!it[kotlinx.coroutines.Job]!!.isActive) {
                    return@withContext com.example.domain.model.BulkDownloadState.Cancelled(
                        completedCount = alreadyCached.size,
                        totalCount = total
                    )
                }
            }

            val surahName = TurkishSurahMetadata.turkishName(surahNum, "Sure $surahNum")
            val existingMetaSource = quranDao.getDatasetMetadata()?.sourceName.orEmpty()
            val needsMealUpgrade = !existingMetaSource.contains("tr.vakfi") && surahNum !in vakfiRefreshedSurahs
            val cachedAyahs = quranDao.getAyahsOnce(surahNum)
            if (cachedAyahs.isNotEmpty() && !needsMealUpgrade) {
                skippedCount++
                alreadyCached.add(surahNum)
                onProgress(
                    com.example.domain.model.BulkDownloadState.Downloading(
                        completedCount = (downloadedCount + skippedCount).coerceAtMost(total),
                        totalCount = total,
                        currentSurahNumber = surahNum,
                        currentSurahNameTr = surahName,
                        skippedCount = skippedCount
                    )
                )
                continue
            }

            onProgress(
                com.example.domain.model.BulkDownloadState.Downloading(
                    completedCount = (downloadedCount + skippedCount).coerceAtMost(total),
                    totalCount = total,
                    currentSurahNumber = surahNum,
                    currentSurahNameTr = surahName,
                    skippedCount = skippedCount
                )
            )

            var success = false
            for (attempt in 1..2) {
                try {
                    val result = loadSurahAyahs(surahNum, forceRefresh = true)
                    if (result is DataResult.Success && result.data.isNotEmpty()) {
                        downloadedCount++
                        alreadyCached.add(surahNum)
                        success = true
                        break
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Retry once after short delay
                }
                if (attempt == 1) {
                    kotlinx.coroutines.delay(450L)
                }
            }
            if (!success) {
                failedSurahs.add(surahNum)
            }
            // Polite pacing for public Al Quran Cloud API
            kotlinx.coroutines.delay(120L)
        }

        val finalSurahCount = quranDao.getCachedSurahNumbersOnce().size
        val finalAyahCount = quranDao.getAyahCount()
        val isComplete = existingMeta >= total &&
            finalSurahCount >= total &&
            finalAyahCount >= QuranConstants.TOTAL_AYAHS

        if (finalAyahCount > 0) {
            quranDao.upsertDatasetMetadata(
                com.example.data.local.entity.DatasetMetadataEntity(
                    id = 1,
                    datasetId = if (isComplete) "alquran_cloud_full_114_vakfi" else "alquran_cloud_partial_${finalSurahCount}_vakfi",
                    datasetLabelTr = if (isComplete) {
                        "Tam Kur'an Veritabanı (TDV + Osmânî)"
                    } else {
                        "Çevrimdışı Önbellek ($finalSurahCount / 114 Sure)"
                    },
                    sourceName = "Al Quran Cloud (quran-uthmani + tr.vakfi)",
                    isTestDataset = !isComplete,
                    lastImportedAtMillis = System.currentTimeMillis()
                )
            )
        }

        if (downloadedCount == 0 && skippedCount == 0 && failedSurahs.isNotEmpty()) {
            com.example.domain.model.BulkDownloadState.Error(
                messageTr = "İnternet bağlantısı kurulamadı. Bağlantınızı kontrol edip tekrar deneyin.",
                completedCount = finalSurahCount,
                totalCount = total,
                failedSurahs = failedSurahs
            )
        } else {
            com.example.domain.model.BulkDownloadState.Completed(
                downloadedCount = downloadedCount,
                skippedCount = skippedCount,
                failedSurahs = failedSurahs
            )
        }
    }

    override suspend fun importBundledTestDataset(): DataResult<DatasetImportSummary> =
        datasetImporter.importBundledTestDataset()

    override suspend fun importQuranDatasetJson(rawJson: String): DataResult<DatasetImportSummary> =
        datasetImporter.importQuranDatasetJson(rawJson)

    override suspend fun importRecitationMetadataJson(rawJson: String): DataResult<RecitationImportSummary> =
        datasetImporter.importRecitationMetadataJson(rawJson)

    override fun observeBookmarks(): Flow<List<ReadingBookmark>> =
        quranDao.observeBookmarks().map { list ->
            list.map {
                ReadingBookmark(
                    surahNumber = it.surahNumber,
                    ayahNumber = it.ayahNumber,
                    surahNameTurkish = it.surahNameTurkish,
                    previewArabic = it.previewArabic,
                    noteTr = it.noteTr,
                    createdAtMillis = it.createdAtMillis
                )
            }
        }

    override suspend fun toggleBookmark(
        surahNumber: Int,
        ayahNumber: Int,
        surahNameTurkish: String,
        previewArabic: String,
        noteTr: String?
    ) = withContext(Dispatchers.IO) {
        val existing = quranDao.findBookmark(surahNumber, ayahNumber)
        if (existing != null) {
            quranDao.deleteBookmark(surahNumber, ayahNumber)
        } else {
            quranDao.insertBookmark(
                UserBookmarkEntity(
                    surahNumber = surahNumber,
                    ayahNumber = ayahNumber,
                    surahNameTurkish = surahNameTurkish,
                    previewArabic = previewArabic.take(90),
                    noteTr = noteTr,
                    createdAtMillis = System.currentTimeMillis()
                )
            )
        }
    }

    private fun SurahEntity.toDomain() = Surah(
        number = number,
        nameArabic = nameArabic,
        nameTurkish = nameTurkish,
        nameTransliteration = nameTransliteration,
        meaningTurkish = meaningTurkish,
        revelationType = revelationType,
        ayahCount = ayahCount,
        startJuz = startJuz
    )

    private fun AyahEntity.toDomain() = Ayah(
        globalNumber = globalNumber,
        surahNumber = surahNumber,
        numberInSurah = numberInSurah,
        textArabicUthmani = textArabicUthmani,
        translationTurkish = translationTurkish,
        audioUrl = audioUrl,
        juzNumber = juzNumber,
        hizbQuarterNumber = hizbQuarterNumber,
        hizbNumber = hizbNumber,
        pageNumber = pageNumber
    )

    private fun TajweedAnnotationEntity.toDomain(ruleNameTr: String) = TajweedAnnotation(
        id = id,
        surahNumber = surahNumber,
        ayahNumber = ayahNumber,
        wordIndex = wordIndex,
        charStart = charStart,
        charEnd = charEnd,
        ruleCode = ruleCode,
        ruleNameTr = ruleNameTr,
        sourceName = sourceName,
        isVerified = isVerified,
        verificationNoteTr = verificationNoteTr
    )
}
