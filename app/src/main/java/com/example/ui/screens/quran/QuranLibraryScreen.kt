package com.example.ui.screens.quran

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.BulkDownloadState
import com.example.domain.model.FeatureStatus
import com.example.domain.model.QuranConstants
import com.example.domain.model.QuranDatabaseStatus
import com.example.domain.model.ReadingBookmark
import com.example.domain.model.Surah
import com.example.ui.components.EmptyOrErrorStateCard
import com.example.ui.components.FeatureStatusBadge
import com.example.ui.components.RubElHizbBadge
import com.example.ui.theme.MurshidThemeTokens
import com.example.ui.theme.arabicTermTextStyle

@Composable
fun QuranLibraryScreen(
    viewModel: QuranViewModel,
    onSurahSelected: (Int, Int) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val state by viewModel.libraryState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val jsonFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                    it.readText()
                }
            }.onSuccess { text ->
                if (!text.isNullOrBlank()) {
                    viewModel.importQuranJson(text)
                }
            }
        }
    }

    LaunchedEffect(state.statusMessageTr) {
        state.statusMessageTr?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusMessage()
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
                .padding(horizontal = 20.dp)
        ) {
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Kur'an Kütüphanesi",
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        FeatureStatusBadge(status = FeatureStatus.IMPLEMENTED)
                    }
                    Text(
                        text = "Osmânî hat • Diyanet meâli • Sesli tilavet • JSON İçe Aktarım",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = stringResource(R.string.cd_theme_toggle)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Offline 114-Surah Archive & JSON Import Panel
            DatabaseStatusCard(
                status = state.databaseStatus,
                cachedSurahCount = state.cachedSurahNumbers.size,
                bulkDownloadState = state.bulkDownloadState,
                isImporting = state.isImporting,
                onDownloadAll = viewModel::startBulkDownload,
                onCancelDownload = viewModel::cancelBulkDownload,
                onLoadFatihaTest = viewModel::importBundledTestDataset,
                onPickJsonFile = { jsonFilePicker.launch(arrayOf("application/json", "text/plain")) }
            )

            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::onSearchQueryChange,
                placeholder = { Text("Sure adı, anlamı veya numara ara…") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = stringResource(R.string.cd_search)
                    )
                },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onSearchQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Outlined.Clear,
                                contentDescription = stringResource(R.string.cd_clear)
                            )
                        }
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("quran_search_input")
            )

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RevelationFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = state.filter == filter,
                        onClick = { viewModel.onFilterChange(filter) },
                        label = {
                            val countSuffix = if (filter == RevelationFilter.BOOKMARKS && state.bookmarks.isNotEmpty()) {
                                " (${state.bookmarks.size})"
                            } else ""
                            Text("${filter.labelTr}$countSuffix")
                        },
                        modifier = Modifier.testTag("quran_filter_${filter.name.lowercase()}")
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))

            when {
                state.isLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            Text(
                                text = "114 sure listesi yükleniyor…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                state.errorTr != null && state.filter != RevelationFilter.BOOKMARKS -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        EmptyOrErrorStateCard(
                            icon = Icons.Outlined.CloudOff,
                            titleTr = "Sureler Yüklenemedi",
                            messageTr = state.errorTr.orEmpty(),
                            actionLabelTr = "Yeniden Dene",
                            onActionClick = { viewModel.refreshSurahs(force = true) }
                        )
                    }
                }
                state.filter == RevelationFilter.BOOKMARKS -> {
                    if (state.bookmarks.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            EmptyOrErrorStateCard(
                                icon = Icons.Filled.Bookmark,
                                titleTr = "Henüz Yer İşareti Yok",
                                messageTr = "Herhangi bir sureyi okuyup beğendiğiniz ayette yer işareti simgesine dokunarak buradan hızlıca dönebilirsiniz."
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(state.bookmarks, key = { "${it.surahNumber}_${it.ayahNumber}" }) { bm ->
                                BookmarkRowCard(
                                    bookmark = bm,
                                    onClick = { onSurahSelected(bm.surahNumber, bm.ayahNumber) }
                                )
                            }
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(state.surahs, key = { it.number }) { surah ->
                            SurahRowCard(
                                surah = surah,
                                isCached = surah.number in state.cachedSurahNumbers,
                                onClick = { onSurahSelected(surah.number, 1) }
                            )
                        }
                        item { Spacer(modifier = Modifier.height(16.dp)) }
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
}

@Composable
private fun DatabaseStatusCard(
    status: QuranDatabaseStatus,
    cachedSurahCount: Int,
    bulkDownloadState: BulkDownloadState,
    isImporting: Boolean,
    onDownloadAll: () -> Unit,
    onCancelDownload: () -> Unit,
    onLoadFatihaTest: () -> Unit,
    onPickJsonFile: () -> Unit
) {
    val extended = MurshidThemeTokens.extended
    val isComplete = status.isCompleteDatabase || cachedSurahCount >= QuranConstants.TOTAL_SURAHS
    val isDownloading = bulkDownloadState is BulkDownloadState.Downloading
    val bgColor = if (isComplete) extended.statusActiveBg else extended.statusPlannedBg.copy(alpha = 0.72f)
    val accentColor = if (isComplete) extended.statusActiveText else extended.statusPlannedText

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("quran_db_status_card"),
        shape = MaterialTheme.shapes.medium,
        color = bgColor,
        border = BorderStroke(0.6.dp, accentColor.copy(alpha = 0.3f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (isComplete) Icons.Outlined.CloudDone else Icons.Outlined.Storage,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (isComplete) {
                        "Tam Çevrimdışı Kur'an Hazır (114 / 114 Sure)"
                    } else {
                        "Çevrimdışı Arşiv: $cachedSurahCount / 114 Sure • ${status.loadedAyahCount} Ayet"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (bulkDownloadState is BulkDownloadState.Downloading) {
                Text(
                    text = "${bulkDownloadState.completedCount} / ${bulkDownloadState.totalCount} • İndiriliyor: ${bulkDownloadState.currentSurahNumber}. ${bulkDownloadState.currentSurahNameTr}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                LinearProgressIndicator(
                    progress = { bulkDownloadState.progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .testTag("bulk_download_progress"),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
            } else {
                Text(
                    text = "Kelime dizini: ${status.loadedWordCount} • Ses kaydı: ${status.loadedRecitationRefCount} • " +
                        "Doğrulanmış tecvid işareti: ${status.verifiedAnnotationCount}/${status.loadedAnnotationCount}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (bulkDownloadState is BulkDownloadState.Error) {
                    Text(
                        text = bulkDownloadState.messageTr,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isDownloading) {
                    OutlinedButton(
                        onClick = onCancelDownload,
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.testTag("cancel_bulk_download_button")
                    ) {
                        Text("Durdur")
                    }
                } else if (!isComplete) {
                    Button(
                        onClick = onDownloadAll,
                        enabled = !isImporting,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("download_all_surahs_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CloudDownload,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(if (cachedSurahCount > 0) "Kalanları İndir" else "114 Sureyi İndir")
                    }
                }

                TextButton(
                    onClick = onLoadFatihaTest,
                    enabled = !isImporting && !isDownloading,
                    colors = ButtonDefaults.textButtonColors(contentColor = accentColor),
                    modifier = Modifier.testTag("import_fatiha_test_button")
                ) {
                    Text(if (isImporting) "Yükleniyor…" else "Fâtiha Hızlı Yükle")
                }
                OutlinedButton(
                    onClick = onPickJsonFile,
                    enabled = !isImporting && !isDownloading,
                    border = BorderStroke(0.75.dp, accentColor.copy(alpha = 0.45f)),
                    modifier = Modifier.testTag("import_json_file_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FileOpen,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("JSON İçe Aktar")
                }
            }
        }
    }
}

@Composable
private fun SurahRowCard(
    surah: Surah,
    isCached: Boolean,
    onClick: () -> Unit
) {
    val extended = MurshidThemeTokens.extended
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("surah_card_${surah.number}"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RubElHizbBadge(
                number = surah.number,
                size = 42.dp
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "${surah.nameTurkish} Suresi",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isCached) {
                        Icon(
                            imageVector = Icons.Outlined.CloudDone,
                            contentDescription = "Çevrimdışı hazır",
                            tint = extended.statusActiveText,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                Text(
                    text = "${surah.meaningTurkish} • ${surah.revelationTypeTr} • ${surah.ayahCount} ayet",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Text(
                    text = surah.nameArabic.replace("سُورَةُ ", "").trim(),
                    style = arabicTermTextStyle(22f),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun BookmarkRowCard(
    bookmark: ReadingBookmark,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(0.75.dp, MurshidThemeTokens.extended.goldAccent.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Bookmark,
                    contentDescription = null,
                    tint = MurshidThemeTokens.extended.goldAccent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "${bookmark.surahNameTurkish} Suresi • ${bookmark.ayahNumber}. Ayet",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Text(
                    text = bookmark.previewArabic,
                    style = arabicTermTextStyle(20f),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
