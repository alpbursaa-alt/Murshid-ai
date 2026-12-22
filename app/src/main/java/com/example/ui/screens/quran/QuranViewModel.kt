package com.example.ui.screens.quran

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.engine.AudioPlaybackState
import com.example.domain.engine.ReferenceAudioPlayer
import com.example.domain.model.AppPreferences
import com.example.domain.model.Ayah
import com.example.domain.model.DataResult
import com.example.domain.model.PracticeType
import com.example.domain.model.QuranDatabaseStatus
import com.example.domain.model.QuranReciter
import com.example.domain.model.QuranReciters
import com.example.domain.model.QuranWord
import com.example.domain.model.ReadingBookmark
import com.example.domain.model.RecitationReference
import com.example.domain.model.Surah
import com.example.domain.model.TajweedAnnotation
import com.example.domain.repository.LearningProgressRepository
import com.example.domain.repository.QuranRepository
import com.example.domain.repository.SettingsRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class RevelationFilter(val labelTr: String) {
    ALL("Tümü"),
    MECCAN("Mekkî"),
    MEDINAN("Medenî"),
    BOOKMARKS("Yer İşaretleri")
}

data class QuranLibraryUiState(
    val isLoading: Boolean = false,
    val isImporting: Boolean = false,
    val errorTr: String? = null,
    val statusMessageTr: String? = null,
    val searchQuery: String = "",
    val filter: RevelationFilter = RevelationFilter.ALL,
    val surahs: List<Surah> = emptyList(),
    val cachedSurahNumbers: Set<Int> = emptySet(),
    val bookmarks: List<ReadingBookmark> = emptyList(),
    val databaseStatus: QuranDatabaseStatus = QuranDatabaseStatus(),
    val bulkDownloadState: com.example.domain.model.BulkDownloadState = com.example.domain.model.BulkDownloadState.Idle
)

data class AyahInspectionState(
    val ayah: Ayah,
    val words: List<QuranWord> = emptyList(),
    val annotations: List<TajweedAnnotation> = emptyList()
)

data class SurahReaderUiState(
    val surah: Surah? = null,
    val ayahs: List<Ayah> = emptyList(),
    val recitationRefsByAyah: Map<Int, RecitationReference> = emptyMap(),
    val selectedAyahNumber: Int = 1,
    val isLoading: Boolean = false,
    val isFromCache: Boolean = false,
    val errorTr: String? = null,
    val sessionLoggedMessage: String? = null,
    val nextSurahPromptNumber: Int? = null,
    val inspection: AyahInspectionState? = null
)

class QuranViewModel(
    private val quranRepository: QuranRepository,
    private val learningProgressRepository: LearningProgressRepository,
    private val settingsRepository: SettingsRepository,
    private val audioPlayer: ReferenceAudioPlayer
) : ViewModel() {

    private val _isLoadingList = MutableStateFlow(false)
    private val _isImporting = MutableStateFlow(false)
    private val _listError = MutableStateFlow<String?>(null)
    private val _statusMessage = MutableStateFlow<String?>(null)
    private val _searchQuery = MutableStateFlow("")
    private val _filter = MutableStateFlow(RevelationFilter.ALL)
    private val _bulkDownloadState = MutableStateFlow<com.example.domain.model.BulkDownloadState>(
        com.example.domain.model.BulkDownloadState.Idle
    )
    private var bulkDownloadJob: Job? = null

    val preferences: StateFlow<AppPreferences> = settingsRepository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferences())

    val playbackState: StateFlow<AudioPlaybackState> = audioPlayer.playbackState

    val bookmarks: StateFlow<List<ReadingBookmark>> = quranRepository.observeBookmarks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val databaseStatus: StateFlow<QuranDatabaseStatus> = quranRepository.observeDatabaseStatus()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), QuranDatabaseStatus())

    private val _cachedSurahNumbers = quranRepository.observeCachedSurahNumbers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    private val _allSurahsCache = quranRepository.observeSurahs()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val libraryState: StateFlow<QuranLibraryUiState> = combine(
        combine(quranRepository.observeSurahs(), _cachedSurahNumbers) { s, c -> s to c },
        bookmarks,
        combine(databaseStatus, _bulkDownloadState) { db, bulk -> db to bulk },
        combine(_searchQuery, _filter) { q, f -> q to f },
        combine(_isLoadingList, _isImporting, _listError, _statusMessage) { l, imp, err, msg ->
            listOf(l, imp, err, msg)
        }
    ) { (allSurahs, cachedSet), savedBookmarks, (dbStatus, bulkState), (query, filter), flags ->
        val loading = flags[0] as Boolean
        val importing = flags[1] as Boolean
        val err = flags[2] as String?
        val msg = flags[3] as String?

        val filtered = allSurahs.filter { surah ->
            val matchesFilter = when (filter) {
                RevelationFilter.ALL, RevelationFilter.BOOKMARKS -> true
                RevelationFilter.MECCAN -> surah.revelationType.equals("Meccan", ignoreCase = true)
                RevelationFilter.MEDINAN -> surah.revelationType.equals("Medinan", ignoreCase = true)
            }
            val matchesQuery = query.isBlank() ||
                surah.nameTurkish.contains(query, ignoreCase = true) ||
                surah.meaningTurkish.contains(query, ignoreCase = true) ||
                surah.number.toString() == query.trim() ||
                surah.nameArabic.contains(query)
            matchesFilter && matchesQuery
        }
        QuranLibraryUiState(
            isLoading = loading && allSurahs.isEmpty(),
            isImporting = importing,
            errorTr = if (allSurahs.isEmpty()) err else null,
            statusMessageTr = msg,
            searchQuery = query,
            filter = filter,
            surahs = filtered,
            cachedSurahNumbers = cachedSet,
            bookmarks = savedBookmarks,
            databaseStatus = dbStatus,
            bulkDownloadState = bulkState
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), QuranLibraryUiState(isLoading = true))

    private val _readerState = MutableStateFlow(SurahReaderUiState())
    val readerState: StateFlow<SurahReaderUiState> = _readerState.asStateFlow()

    private var recitationObserverJob: Job? = null
    private var inspectionObserverJob: Job? = null

    init {
        refreshSurahs(force = false)
        viewModelScope.launch {
            settingsRepository.preferences.collect { prefs ->
                audioPlayer.setPlaybackSpeed(prefs.playbackSpeed)
            }
        }
        audioPlayer.setOnAyahCompletedListener { finishedSurah, finishedAyah ->
            handleAyahPlaybackCompleted(finishedSurah, finishedAyah)
        }
    }

    override fun onCleared() {
        audioPlayer.setOnAyahCompletedListener(null)
        super.onCleared()
    }

    private fun handleAyahPlaybackCompleted(finishedSurah: Int, finishedAyah: Int) {
        val state = _readerState.value
        val prefs = preferences.value
        if (state.surah?.number != finishedSurah && state.ayahs.firstOrNull()?.surahNumber != finishedSurah) {
            return
        }
        if (!prefs.autoPlayNextAyah) return

        val finishedIdx = state.ayahs.indexOfFirst { it.numberInSurah == finishedAyah }
        if (finishedIdx >= 0 && finishedIdx < state.ayahs.lastIndex) {
            val nextAyah = state.ayahs[finishedIdx + 1]
            selectAyah(nextAyah.numberInSurah)
            val url = resolveAudioUrl(nextAyah)
            audioPlayer.playAyah(nextAyah.globalNumber, nextAyah.surahNumber, nextAyah.numberInSurah, url)
        } else if (finishedIdx == state.ayahs.lastIndex && finishedSurah < 114) {
            val nextSurah = finishedSurah + 1
            if (prefs.autoAdvanceNextSurah) {
                loadSurah(surahNumber = nextSurah, forceRefresh = false, autoPlayFirstAyah = true)
            } else {
                _readerState.value = _readerState.value.copy(nextSurahPromptNumber = nextSurah)
            }
        }
    }

    fun refreshSurahs(force: Boolean = true) {
        viewModelScope.launch {
            _isLoadingList.value = true
            _listError.value = null
            when (val result = quranRepository.refreshSurahs(force = force)) {
                is DataResult.Success -> _listError.value = null
                is DataResult.Error -> _listError.value = result.messageTr
            }
            _isLoadingList.value = false
        }
    }

    fun importBundledTestDataset() {
        viewModelScope.launch {
            _isImporting.value = true
            when (val result = quranRepository.importBundledTestDataset()) {
                is DataResult.Success -> {
                    val s = result.data
                    _statusMessage.value =
                        "Fâtiha test veri seti yüklendi (${s.importedSurahCount} sure, ${s.importedAyahCount} ayet, ${s.importedWordCount} kelime). Tam Kur'an değildir."
                    _listError.value = null
                }
                is DataResult.Error -> {
                    _statusMessage.value = result.messageTr
                }
            }
            _isImporting.value = false
        }
    }

    fun importQuranJson(rawJson: String) {
        viewModelScope.launch {
            _isImporting.value = true
            when (val result = quranRepository.importQuranDatasetJson(rawJson)) {
                is DataResult.Success -> {
                    val s = result.data
                    val suffix = if (s.isTestDataset) " (Kısmi / Test Veri Seti)" else " (Tam Veri Seti)"
                    _statusMessage.value =
                        "${s.datasetLabelTr}: ${s.importedSurahCount} sure, ${s.importedAyahCount} ayet, ${s.importedWordCount} kelime içe aktarıldı$suffix."
                    _listError.value = null
                }
                is DataResult.Error -> {
                    _statusMessage.value = result.messageTr
                }
            }
            _isImporting.value = false
        }
    }

    fun startBulkDownload() {
        if (bulkDownloadJob?.isActive == true) return
        bulkDownloadJob = viewModelScope.launch {
            _bulkDownloadState.value = com.example.domain.model.BulkDownloadState.Downloading(
                completedCount = _cachedSurahNumbers.value.size,
                totalCount = 114,
                currentSurahNumber = 1,
                currentSurahNameTr = "Hazırlanıyor..."
            )
            try {
                val finalState = quranRepository.downloadAllSurahsForOffline { progress ->
                    _bulkDownloadState.value = progress
                }
                _bulkDownloadState.value = finalState
                when (finalState) {
                    is com.example.domain.model.BulkDownloadState.Completed -> {
                        val failedInfo = if (finalState.failedSurahs.isNotEmpty()) {
                            " (${finalState.failedSurahs.size} sure indirilemedi)"
                        } else ""
                        _statusMessage.value =
                            "İndirme tamamlandı: ${finalState.downloadedCount} yeni sure indirildi, ${finalState.skippedCount} sure önbellekteydi$failedInfo."
                    }
                    is com.example.domain.model.BulkDownloadState.Error -> {
                        _statusMessage.value = finalState.messageTr
                    }
                    else -> Unit
                }
            } catch (_: kotlinx.coroutines.CancellationException) {
                _bulkDownloadState.value = com.example.domain.model.BulkDownloadState.Cancelled(
                    completedCount = _cachedSurahNumbers.value.size,
                    totalCount = 114
                )
                _statusMessage.value = "İndirme durduruldu. İndirilen sureler çevrimdışı saklandı."
            }
        }
    }

    fun cancelBulkDownload() {
        bulkDownloadJob?.cancel()
        bulkDownloadJob = null
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    fun onFilterChange(filter: RevelationFilter) {
        _filter.value = filter
    }

    fun loadSurah(
        surahNumber: Int,
        forceRefresh: Boolean = false,
        autoPlayFirstAyah: Boolean = false
    ) {
        recitationObserverJob?.cancel()
        recitationObserverJob = viewModelScope.launch {
            quranRepository.observeRecitationReferencesForSurah(surahNumber).collect { refs ->
                _readerState.value = _readerState.value.copy(
                    recitationRefsByAyah = refs.associateBy { it.ayahNumber }
                )
            }
        }

        viewModelScope.launch {
            val surahMeta = _allSurahsCache.value.firstOrNull { it.number == surahNumber }
            _readerState.value = _readerState.value.copy(
                surah = surahMeta,
                isLoading = true,
                errorTr = null,
                nextSurahPromptNumber = null
            )

            when (val result = quranRepository.loadSurahAyahs(surahNumber, forceRefresh = forceRefresh)) {
                is DataResult.Success -> {
                    val resolvedSurah = surahMeta ?: _allSurahsCache.value.firstOrNull { it.number == surahNumber }
                    val firstAyah = result.data.firstOrNull()
                    _readerState.value = _readerState.value.copy(
                        surah = resolvedSurah,
                        ayahs = result.data,
                        selectedAyahNumber = firstAyah?.numberInSurah ?: 1,
                        isLoading = false,
                        isFromCache = result.isFromCache,
                        errorTr = null,
                        nextSurahPromptNumber = null
                    )
                    if (resolvedSurah != null) {
                        settingsRepository.updateLastRead(
                            surahNumber = resolvedSurah.number,
                            ayahNumber = 1,
                            surahNameTurkish = resolvedSurah.nameTurkish
                        )
                    }
                    if (autoPlayFirstAyah && firstAyah != null) {
                        val url = resolveAudioUrl(firstAyah)
                        audioPlayer.playAyah(
                            firstAyah.globalNumber,
                            firstAyah.surahNumber,
                            firstAyah.numberInSurah,
                            url
                        )
                    }
                }
                is DataResult.Error -> {
                    _readerState.value = _readerState.value.copy(
                        surah = surahMeta,
                        isLoading = false,
                        errorTr = result.messageTr
                    )
                }
            }
        }
    }

    fun selectAyah(ayahNumber: Int) {
        _readerState.value = _readerState.value.copy(selectedAyahNumber = ayahNumber)
    }

    fun openAyahInspection(ayah: Ayah) {
        inspectionObserverJob?.cancel()
        _readerState.value = _readerState.value.copy(
            inspection = AyahInspectionState(ayah = ayah)
        )
        inspectionObserverJob = viewModelScope.launch {
            combine(
                quranRepository.observeWordsForAyah(ayah.surahNumber, ayah.numberInSurah),
                quranRepository.observeTajweedAnnotationsForAyah(ayah.surahNumber, ayah.numberInSurah)
            ) { words, annotations ->
                words to annotations
            }.collect { (words, annotations) ->
                _readerState.value = _readerState.value.copy(
                    inspection = AyahInspectionState(
                        ayah = ayah,
                        words = words,
                        annotations = annotations
                    )
                )
            }
        }
    }

    fun closeAyahInspection() {
        inspectionObserverJob?.cancel()
        _readerState.value = _readerState.value.copy(inspection = null)
    }

    fun toggleTranslation(show: Boolean) {
        viewModelScope.launch { settingsRepository.setShowTurkishTranslation(show) }
    }

    fun adjustArabicFontSize(deltaSp: Float) {
        val next = (preferences.value.arabicFontSizeSp + deltaSp).coerceIn(20f, 44f)
        viewModelScope.launch { settingsRepository.setArabicFontSizeSp(next) }
    }

    fun setAutoPlayNextAyah(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoPlayNextAyah(enabled) }
    }

    fun setAutoAdvanceNextSurah(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoAdvanceNextSurah(enabled) }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.75f, 1.5f)
        audioPlayer.setPlaybackSpeed(clamped)
        viewModelScope.launch { settingsRepository.setPlaybackSpeed(clamped) }
    }

    fun cyclePlaybackSpeed() {
        val current = preferences.value.playbackSpeed
        val next = when {
            current < 0.9f -> 1.0f
            current < 1.15f -> 1.25f
            current < 1.4f -> 1.5f
            else -> 0.75f
        }
        setPlaybackSpeed(next)
    }

    fun openNextSurahAndPlay(nextSurahNumber: Int) {
        val safeNext = nextSurahNumber.coerceIn(1, 114)
        loadSurah(surahNumber = safeNext, forceRefresh = false, autoPlayFirstAyah = true)
    }

    fun clearNextSurahPrompt() {
        _readerState.value = _readerState.value.copy(nextSurahPromptNumber = null)
    }

    fun selectReciter(reciter: QuranReciter) {
        viewModelScope.launch {
            settingsRepository.setSelectedReciterId(reciter.id)
            val currentPlayback = playbackState.value
            if (currentPlayback is AudioPlaybackState.Playing) {
                val targetAyah = _readerState.value.ayahs.firstOrNull {
                    it.globalNumber == currentPlayback.ayahGlobalNumber
                }
                if (targetAyah != null) {
                    val url = reciter.buildAyahAudioUrl(targetAyah.surahNumber, targetAyah.numberInSurah)
                    audioPlayer.stop()
                    audioPlayer.playAyah(targetAyah.globalNumber, targetAyah.surahNumber, targetAyah.numberInSurah, url)
                }
            }
        }
    }

    fun resolveAudioUrl(ayah: Ayah): String {
        val activeReciter = QuranReciters.byId(preferences.value.selectedReciterId)
        return activeReciter.buildAyahAudioUrl(ayah.surahNumber, ayah.numberInSurah)
    }

    fun toggleAudioForAyah(ayah: Ayah) {
        val url = resolveAudioUrl(ayah)
        _readerState.value = _readerState.value.copy(selectedAyahNumber = ayah.numberInSurah)
        audioPlayer.playAyah(ayah.globalNumber, ayah.surahNumber, ayah.numberInSurah, url)
    }

    fun playAdjacentAyah(step: Int) {
        val state = _readerState.value
        if (state.ayahs.isEmpty()) return
        val currentIdx = state.ayahs.indexOfFirst { it.numberInSurah == state.selectedAyahNumber }
            .takeIf { it >= 0 } ?: 0
        val nextIdx = (currentIdx + step).coerceIn(0, state.ayahs.lastIndex)
        val target = state.ayahs[nextIdx]
        selectAyah(target.numberInSurah)
        val url = resolveAudioUrl(target) ?: return
        audioPlayer.playAyah(target.globalNumber, target.surahNumber, target.numberInSurah, url)
    }

    fun stopAudio() {
        audioPlayer.stop()
    }

    fun toggleBookmark(surahNameTurkish: String, ayah: Ayah) {
        viewModelScope.launch {
            quranRepository.toggleBookmark(
                surahNumber = ayah.surahNumber,
                ayahNumber = ayah.numberInSurah,
                surahNameTurkish = surahNameTurkish,
                previewArabic = ayah.textArabicUthmani
            )
            settingsRepository.updateLastRead(ayah.surahNumber, ayah.numberInSurah, surahNameTurkish)
        }
    }

    fun logReadingSession(surah: Surah, durationMinutes: Int) {
        viewModelScope.launch {
            learningProgressRepository.logPracticeSession(
                type = PracticeType.READING,
                surahNumber = surah.number,
                surahNameTurkish = surah.nameTurkish,
                ayahRange = "1–${surah.ayahCount}",
                durationMinutes = durationMinutes,
                notesTr = "${surah.nameTurkish} suresi tilavet kaydı"
            )
            _readerState.value = _readerState.value.copy(
                sessionLoggedMessage = "$durationMinutes dakikalık ${surah.nameTurkish} tilaveti kaydedildi."
            )
        }
    }

    fun clearSessionMessage() {
        _readerState.value = _readerState.value.copy(sessionLoggedMessage = null)
    }
}
