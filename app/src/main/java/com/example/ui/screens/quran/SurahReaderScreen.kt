package com.example.ui.screens.quran

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.TextDecrease
import androidx.compose.material.icons.outlined.TextIncrease
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.engine.AudioPlaybackState
import com.example.domain.model.QuranReciters
import com.example.ui.components.EmptyOrErrorStateCard
import com.example.ui.components.ManuscriptDivider
import com.example.ui.components.QuranVerseCard
import com.example.ui.components.ReciterPickerBottomSheet
import com.example.ui.theme.MurshidThemeTokens
import com.example.ui.theme.arabicTermTextStyle
import com.example.ui.theme.quranArabicTextStyle
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SurahReaderScreen(
    surahNumber: Int,
    initialAyahNumber: Int,
    viewModel: QuranViewModel,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.readerState.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()

    val bookmarkedKeys = remember(bookmarks) {
        bookmarks.map { it.surahNumber to it.ayahNumber }.toSet()
    }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var showLogDialog by remember { mutableStateOf(false) }
    var showAyahJumpDialog by remember { mutableStateOf(false) }
    var showReciterPicker by remember { mutableStateOf(false) }
    var appliedInitialAyah by remember(surahNumber) { mutableStateOf(false) }
    val activeSurahNumber = state.surah?.number ?: surahNumber

    LaunchedEffect(surahNumber) {
        if (viewModel.readerState.value.surah?.number != surahNumber) {
            viewModel.loadSurah(surahNumber)
        }
    }

    LaunchedEffect(state.surah?.number, state.ayahs.size, initialAyahNumber) {
        if (!appliedInitialAyah && state.surah?.number == surahNumber && state.ayahs.isNotEmpty() && initialAyahNumber > 1) {
            appliedInitialAyah = true
            val targetIdx = (initialAyahNumber - 1).coerceIn(0, state.ayahs.lastIndex)
            viewModel.selectAyah(initialAyahNumber)
            listState.scrollToItem(targetIdx + 1)
        }
    }

    LaunchedEffect(playbackState, state.ayahs) {
        val playing = playbackState as? AudioPlaybackState.Playing ?: return@LaunchedEffect
        val idx = state.ayahs.indexOfFirst { it.globalNumber == playing.ayahGlobalNumber }
        if (idx >= 0) {
            listState.animateScrollToItem(if (idx == 0) 0 else idx + 1)
        }
    }

    LaunchedEffect(state.nextSurahPromptNumber) {
        val nextNo = state.nextSurahPromptNumber ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = "Sure tamamlandı. $nextNo. sureye geçmek ister misiniz?",
            actionLabel = "Sonraki Sure",
            withDismissAction = true,
            duration = SnackbarDuration.Long
        )
        viewModel.clearNextSurahPrompt()
        if (result == SnackbarResult.ActionPerformed) {
            viewModel.openNextSurahAndPlay(nextNo)
        }
    }

    LaunchedEffect(state.sessionLoggedMessage) {
        state.sessionLoggedMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearSessionMessage()
        }
    }

    LaunchedEffect(playbackState) {
        val err = playbackState as? AudioPlaybackState.Error
        if (err != null) {
            snackbarHostState.showSnackbar(err.messageTr)
        }
    }

    val activeReciter = remember(prefs.selectedReciterId) {
        QuranReciters.byId(prefs.selectedReciterId)
    }
    val activeReciterName = "${activeReciter.nameTr} (${activeReciter.styleTr})"

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                navigationIcon = {
                    IconButton(
                        onClick = {
                            viewModel.stopAudio()
                            onBack()
                        },
                        modifier = Modifier.testTag("reader_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = state.surah?.let { "${it.nameTurkish} Suresi" } ?: "$activeSurahNumber. Sure",
                            style = MaterialTheme.typography.titleLarge
                        )
                        val metaText = state.surah?.let {
                            "${it.meaningTurkish} • ${it.revelationTypeTr} • ${it.ayahCount} ayet" +
                                if (state.isFromCache) " • Yerel" else ""
                        } ?: "Osmânî Hat & TDV Meâli"
                        Text(
                            text = metaText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.toggleTranslation(!prefs.showTurkishTranslation) },
                        modifier = Modifier.testTag("reader_toggle_translation")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Translate,
                            contentDescription = "Türkçe meâl görünümünü değiştir",
                            tint = if (prefs.showTurkishTranslation) {
                                MurshidThemeTokens.extended.goldAccent
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = stringResource(R.string.cd_theme_toggle)
                        )
                    }
                }
            )

            // Quick Reader Controls: Ayah Navigator + Adjustable Arabic Text Size
            if (state.ayahs.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TextButton(
                            onClick = { showAyahJumpDialog = true },
                            modifier = Modifier.testTag("reader_ayah_jump_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FormatListNumbered,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Ayet: ${state.selectedAyahNumber} / ${state.ayahs.size}")
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { viewModel.adjustArabicFontSize(-2f) },
                                modifier = Modifier.testTag("reader_font_decrease")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.TextDecrease,
                                    contentDescription = "Arapça yazı boyutunu küçült",
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Text(
                                text = "${prefs.arabicFontSizeSp.toInt()}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            IconButton(
                                onClick = { viewModel.adjustArabicFontSize(2f) },
                                modifier = Modifier.testTag("reader_font_increase")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.TextIncrease,
                                    contentDescription = "Arapça yazı boyutunu büyüt",
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.TopCenter
            ) {
                when {
                    state.isLoading -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator()
                                Text(
                                    text = "Osmânî metin ve ayet bazlı meâl alınıyor…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    state.errorTr != null -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            EmptyOrErrorStateCard(
                                icon = Icons.Outlined.CloudOff,
                                titleTr = "Sure Yüklenemedi",
                                messageTr = state.errorTr.orEmpty(),
                                actionLabelTr = "Yeniden Dene",
                                onActionClick = { viewModel.loadSurah(activeSurahNumber, forceRefresh = true) }
                            )
                        }
                    }
                    else -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 840.dp),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.large,
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(
                                        0.75.dp,
                                        MurshidThemeTokens.extended.goldAccent.copy(alpha = 0.45f)
                                    )
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(18.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (activeSurahNumber != 1 && activeSurahNumber != 9) {
                                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                                Text(
                                                    text = "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ",
                                                    style = quranArabicTextStyle(prefs.arabicFontSizeSp),
                                                    color = MaterialTheme.colorScheme.primary,
                                                    textAlign = TextAlign.Center
                                                )
                                            }
                                        }
                                        ManuscriptDivider()
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Tilaveti tamamladığında kaydet",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            TextButton(
                                                onClick = { showLogDialog = true },
                                                modifier = Modifier.testTag("log_reading_session_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.DoneAll,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.size(6.dp))
                                                Text("Okudum")
                                            }
                                        }
                                    }
                                }
                            }

                            items(state.ayahs, key = { it.globalNumber }) { ayah ->
                                val surahNameTr = state.surah?.nameTurkish ?: "$activeSurahNumber. Sure"
                                QuranVerseCard(
                                    ayah = ayah,
                                    arabicFontSizeSp = prefs.arabicFontSizeSp,
                                    showTranslation = prefs.showTurkishTranslation,
                                    isBookmarked = bookmarkedKeys.contains(ayah.surahNumber to ayah.numberInSurah),
                                    playbackState = playbackState,
                                    hasAudioReference = true,
                                    isHighlighted = ayah.numberInSurah == state.selectedAyahNumber,
                                    onPlayClick = { viewModel.toggleAudioForAyah(ayah) },
                                    onBookmarkClick = { viewModel.toggleBookmark(surahNameTr, ayah) },
                                    onInspectWordsClick = { viewModel.openAyahInspection(ayah) }
                                )
                            }

                            item { Spacer(modifier = Modifier.height(16.dp)) }
                        }
                    }
                }
            }

            // Verse-by-Verse Playback Control Bar (overflow-safe 2-row layout)
            if (state.ayahs.isNotEmpty()) {
                val currentAyah = state.ayahs.firstOrNull { it.numberInSurah == state.selectedAyahNumber }
                    ?: state.ayahs.first()
                val isPlayingCurrent = playbackState is AudioPlaybackState.Playing &&
                    (playbackState as AudioPlaybackState.Playing).ayahGlobalNumber == currentAyah.globalNumber
                val speedLabel = formatPlaybackSpeed(prefs.playbackSpeed)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .clickable { showReciterPicker = true }
                                    .padding(vertical = 4.dp)
                                    .testTag("reader_pick_reciter_button")
                            ) {
                                Text(
                                    text = "Ayet ${currentAyah.numberInSurah} • Kâri Değiştir",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = activeReciterName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { viewModel.playAdjacentAyah(-1) },
                                    modifier = Modifier.testTag("reader_prev_ayah_audio")
                                ) {
                                    Icon(Icons.Filled.SkipPrevious, contentDescription = "Önceki ayeti oynat")
                                }
                                IconButton(
                                    onClick = { viewModel.toggleAudioForAyah(currentAyah) },
                                    modifier = Modifier.testTag("reader_play_pause_bar")
                                ) {
                                    Icon(
                                        imageVector = if (isPlayingCurrent) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                        contentDescription = if (isPlayingCurrent) "Duraklat" else "Oynat",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.playAdjacentAyah(1) },
                                    modifier = Modifier.testTag("reader_next_ayah_audio")
                                ) {
                                    Icon(Icons.Filled.SkipNext, contentDescription = "Sonraki ayeti oynat")
                                }
                                if (playbackState !is AudioPlaybackState.Idle) {
                                    IconButton(onClick = viewModel::stopAudio) {
                                        Icon(
                                            Icons.Outlined.Stop,
                                            contentDescription = stringResource(R.string.cd_stop_audio)
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = prefs.autoPlayNextAyah,
                                onClick = { viewModel.setAutoPlayNextAyah(!prefs.autoPlayNextAyah) },
                                label = { Text("Oto-Ayet") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.PlaylistPlay,
                                        contentDescription = null,
                                        modifier = Modifier.size(FilterChipDefaults.IconSize)
                                    )
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("reader_autoplay_ayah_chip")
                            )
                            FilterChip(
                                selected = prefs.autoAdvanceNextSurah,
                                onClick = { viewModel.setAutoAdvanceNextSurah(!prefs.autoAdvanceNextSurah) },
                                label = { Text("Oto-Sure") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.QueueMusic,
                                        contentDescription = null,
                                        modifier = Modifier.size(FilterChipDefaults.IconSize)
                                    )
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("reader_autoplay_surah_chip")
                            )
                            FilterChip(
                                selected = kotlin.math.abs(prefs.playbackSpeed - 1.0f) > 0.05f,
                                onClick = viewModel::cyclePlaybackSpeed,
                                label = { Text("Hız: $speedLabel") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Speed,
                                        contentDescription = null,
                                        modifier = Modifier.size(FilterChipDefaults.IconSize)
                                    )
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("reader_playback_speed_chip")
                            )
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp)
        )
    }

    // Ayah Jump Dialog
    if (showAyahJumpDialog && state.ayahs.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showAyahJumpDialog = false },
            title = { Text("Ayete Git") },
            text = {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 52.dp),
                    modifier = Modifier.height(260.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(state.ayahs, key = { it.globalNumber }) { ayah ->
                        Surface(
                            modifier = Modifier
                                .height(48.dp)
                                .clickable {
                                    viewModel.selectAyah(ayah.numberInSurah)
                                    showAyahJumpDialog = false
                                    scope.launch {
                                        val idx = state.ayahs.indexOfFirst { it.numberInSurah == ayah.numberInSurah }
                                        if (idx >= 0) listState.animateScrollToItem(idx + 1)
                                    }
                                },
                            shape = MaterialTheme.shapes.small,
                            color = if (ayah.numberInSurah == state.selectedAyahNumber) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = ayah.numberInSurah.toString(),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (ayah.numberInSurah == state.selectedAyahNumber) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAyahJumpDialog = false }) { Text("Kapat") }
            }
        )
    }

    // Word-level Index & Tajweed Annotation Inspection Sheet
    val inspection = state.inspection
    if (inspection != null) {
        val extended = MurshidThemeTokens.extended
        ModalBottomSheet(
            onDismissRequest = viewModel::closeAyahInspection,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "${inspection.ayah.surahNumber}:${inspection.ayah.numberInSurah} Kelime Dizini & Tecvid",
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = "${inspection.ayah.juzNumber}. Cüz" +
                        (inspection.ayah.hizbNumber?.let { " • $it. Hizb" }.orEmpty()) +
                        " • Genel Ayet #${inspection.ayah.globalNumber} • ${inspection.words.size} kelime",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        inspection.words.forEach { w ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = w.textArabicUthmani,
                                        style = arabicTermTextStyle(20f),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "#${w.wordIndex} (${w.charStartInAyah}-${w.charEndInAyah})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                ManuscriptDivider()
                Text(
                    text = "Tecvid İşaretlemeleri",
                    style = MaterialTheme.typography.titleSmall
                )
                if (inspection.annotations.isEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        color = extended.statusPlannedBg.copy(alpha = 0.75f)
                    ) {
                        Text(
                            text = "Bu ayet için doğrulanmış tecvid işaretlemesi henüz içe aktarılmamıştır. Doğrulanmamış otomatik işaretleme üretilmez.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                } else {
                    inspection.annotations.forEach { ann ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.small,
                            color = if (ann.isVerified) extended.statusActiveBg else extended.statusPlannedBg
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "${ann.ruleNameTr} • Kelime #${ann.wordIndex} [${ann.charStart}-${ann.charEnd}]",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    text = if (ann.isVerified) "Doğrulanmış • Kaynak: ${ann.sourceName}"
                                    else "DOĞRULANMAMIŞ • ${ann.verificationNoteTr ?: ann.sourceName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLogDialog && state.surah != null) {
        var minutes by remember { mutableFloatStateOf(10f) }
        AlertDialog(
            onDismissRequest = { showLogDialog = false },
            title = { Text("Tilavet Oturumunu Kaydet") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${state.surah?.nameTurkish} Suresi için yaklaşık okuma süreni seç:",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "${minutes.toInt()} dakika",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Slider(
                        value = minutes,
                        onValueChange = { minutes = it },
                        valueRange = 1f..60f
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    state.surah?.let { viewModel.logReadingSession(it, minutes.toInt()) }
                    showLogDialog = false
                }) {
                    Text("Kaydet")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogDialog = false }) {
                    Text("İptal")
                }
            }
        )
    }

    if (showReciterPicker) {
        ReciterPickerBottomSheet(
            selectedReciterId = prefs.selectedReciterId,
            onReciterSelected = { reciter ->
                viewModel.selectReciter(reciter)
                showReciterPicker = false
            },
            onDismiss = { showReciterPicker = false }
        )
    }
}

private fun formatPlaybackSpeed(speed: Float): String = when {
    speed < 0.88f -> "0.75x"
    speed < 1.13f -> "1.0x"
    speed < 1.38f -> "1.25x"
    else -> "1.5x"
}
