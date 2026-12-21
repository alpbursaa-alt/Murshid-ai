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
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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

            // Honest Local Database Completeness & JSON Import Panel
            DatabaseStatusCard(
                status = state.databaseStatus,
                isImporting = state.isImporting,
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
    isImporting: Boolean,
    onLoadFatihaTest: () -> Unit,
    onPickJsonFile: () -> Unit
) {
    val extended = MurshidThemeTokens.extended
    val isComplete = status.isCompleteDatabase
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
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Storage,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = status.completionLabelTr,
                    style = MaterialTheme.typography.labelLarge,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "Kelime dizini: ${status.loadedWordCount} • Ses kaydı: ${status.loadedRecitationRefCount} • " +
                    "Doğrulanmış tecvid işareti: ${status.verifiedAnnotationCount}/${status.loadedAnnotationCount}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!isComplete && status.loadedAyahCount < QuranConstants.TOTAL_AYAHS) {
                Text(
                    text = "Kısmi veya test verisi asla tam Kur'an veritabanı olarak sunulmaz.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onLoadFatihaTest,
                    enabled = !isImporting,
                    colors = ButtonDefaults.textButtonColors(contentColor = accentColor),
                    modifier = Modifier.testTag("import_fatiha_test_button")
                ) {
                    Text(if (isImporting) "Yükleniyor…" else "Fâtiha Test Seti")
                }
                OutlinedButton(
                    onClick = onPickJsonFile,
                    enabled = !isImporting,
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
    onClick: () -> Unit
) {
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
                Text(
                    text = "${surah.nameTurkish} Suresi",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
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
