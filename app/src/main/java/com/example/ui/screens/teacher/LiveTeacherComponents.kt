package com.example.ui.screens.teacher

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.domain.model.AlignedQuranWord
import com.example.domain.model.Ayah
import com.example.domain.model.FindingCategory
import com.example.domain.model.RecitationCaptureMode
import com.example.domain.model.RecitationFinding
import com.example.domain.model.Surah
import com.example.domain.model.TeacherChatMessage
import com.example.domain.model.TeacherMessageRole
import com.example.domain.model.WordAlignmentStatus
import com.example.ui.components.RubElHizbBadge
import com.example.ui.theme.MurshidThemeTokens
import com.example.ui.theme.arabicTermTextStyle
import com.example.ui.theme.quranArabicTextStyle

@Composable
internal fun CaptureModeSwitcher(
    selectedMode: RecitationCaptureMode,
    enabled: Boolean,
    onModeSelected: (RecitationCaptureMode) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RecitationCaptureMode.entries.forEach { mode ->
                    val selected = mode == selectedMode
                    val icon = if (mode == RecitationCaptureMode.AYAH_BY_AYAH) {
                        Icons.Outlined.Mic
                    } else {
                        Icons.Outlined.GraphicEq
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(MaterialTheme.shapes.small)
                            .clickable(enabled = enabled) { onModeSelected(mode) }
                            .testTag("capture_mode_${mode.name.lowercase()}"),
                        shape = MaterialTheme.shapes.small,
                        color = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(
                            width = if (selected) 1.dp else 0.6.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = if (selected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = mode.shortLabelTr,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            Text(
                text = selectedMode.descriptionTr,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SurahPickerBottomSheet(
    surahs: List<Surah>,
    cachedSurahNumbers: Set<Int>,
    selectedSurahNumber: Int,
    onSurahSelected: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val extended = MurshidThemeTokens.extended

    val filtered = remember(surahs, query) {
        surahs.filter { s ->
            query.isBlank() ||
                s.nameTurkish.contains(query, ignoreCase = true) ||
                s.meaningTurkish.contains(query, ignoreCase = true) ||
                s.number.toString() == query.trim() ||
                s.nameArabic.contains(query)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Çalışılacak Sureyi Seçin",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Sure adı veya numara ara…") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Outlined.Clear, contentDescription = "Temizle")
                        }
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("teacher_surah_search_input")
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                items(filtered, key = { it.number }) { surah ->
                    val isSelected = surah.number == selectedSurahNumber
                    val isCached = surah.number in cachedSurahNumbers
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .clickable { onSurahSelected(surah.number) }
                            .testTag("teacher_pick_surah_${surah.number}"),
                        shape = MaterialTheme.shapes.medium,
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        else MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(
                            width = if (isSelected) 1.dp else 0.6.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            RubElHizbBadge(number = surah.number, size = 36.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "${surah.nameTurkish} Suresi",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (isCached) {
                                        Icon(
                                            imageVector = Icons.Outlined.CloudDone,
                                            contentDescription = "Çevrimdışı hazır",
                                            tint = extended.statusActiveText,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "${surah.ayahCount} ayet • ${surah.revelationTypeTr}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                Text(
                                    text = surah.nameArabic.replace("سُورَةُ ", "").trim(),
                                    style = arabicTermTextStyle(20f),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AyahRangeCompactSelector(
    surahNameTr: String,
    totalAyahCount: Int,
    startAyah: Int,
    endAyah: Int,
    enabled: Boolean,
    onSelectRange: (Int, Int) -> Unit,
    onOpenSurahPicker: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$surahNameTr Suresi • Ayet $startAyah–$endAyah",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Toplam $totalAyahCount ayet içinden çalışma aralığı",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = onOpenSurahPicker,
                    enabled = enabled,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("teacher_open_surah_picker")
                ) {
                    Text("Sure Değiştir")
                }
            }

            if (totalAyahCount > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val quickRanges = buildList {
                        add(1 to totalAyahCount)
                        if (totalAyahCount >= 4) add(1 to 4)
                        if (totalAyahCount >= 7) {
                            add(1 to 7)
                            if (totalAyahCount > 7) add(5 to minOf(10, totalAyahCount))
                        }
                        if (totalAyahCount >= 14) {
                            add(1 to 10)
                            add(11 to minOf(20, totalAyahCount))
                        }
                    }.distinct()

                    quickRanges.forEach { (s, e) ->
                        val selected = startAyah == s && endAyah == e
                        FilterChip(
                            selected = selected,
                            enabled = enabled,
                            onClick = { onSelectRange(s, e) },
                            label = { Text(if (s == 1 && e == totalAyahCount) "Tümü ($s–$e)" else "$s–$e") },
                            modifier = Modifier.testTag("range_${s}_${e}")
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AlignedAyahDisplayCard(
    surahNameTr: String,
    ayah: Ayah,
    words: List<AlignedQuranWord>,
    heardTranscriptArabic: String?,
    scorePercent: Int?,
    lastResultWasClear: Boolean,
    lastResultSummaryTr: String?,
    modelNameUsed: String?,
    refereeSummaryTr: String? = null,
    isPlayingReference: Boolean,
    isRepeatingThisAyah: Boolean,
    onWordTapped: (AlignedQuranWord) -> Unit,
    onPlayReference: () -> Unit,
    onRepeatAyah: () -> Unit,
    onAskGuidance: () -> Unit
) {
    val extended = MurshidThemeTokens.extended

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("aligned_ayah_card_${ayah.numberInSurah}"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(
            width = if (isRepeatingThisAyah) 1.5.dp else 0.9.dp,
            color = if (isRepeatingThisAyah) extended.goldAccent
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Ayah Header + Score
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    RubElHizbBadge(number = ayah.numberInSurah, size = 34.dp)
                    Column {
                        Text(
                            text = "$surahNameTr • ${ayah.numberInSurah}. Ayet",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (isRepeatingThisAyah) {
                            Text(
                                text = "Tekrar Modu Aktif",
                                style = MaterialTheme.typography.labelSmall,
                                color = extended.goldAccent
                            )
                        } else if (!modelNameUsed.isNullOrBlank()) {
                            Text(
                                text = "Model: $modelNameUsed",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (scorePercent != null) {
                    val badgeBg = when {
                        scorePercent >= 85 -> extended.statusActiveBg
                        scorePercent >= 60 -> extended.statusPlannedBg
                        else -> MaterialTheme.colorScheme.errorContainer
                    }
                    val badgeFg = when {
                        scorePercent >= 85 -> extended.statusActiveText
                        scorePercent >= 60 -> extended.statusPlannedText
                        else -> MaterialTheme.colorScheme.onErrorContainer
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = badgeBg
                    ) {
                        Text(
                            text = "%$scorePercent",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = badgeFg,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            // Live Word-by-Word Arabic Error Map (RTL)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    words.forEach { word ->
                        val isErrorWord = word.status == WordAlignmentStatus.OMITTED ||
                            word.status == WordAlignmentStatus.WRONG_WORD

                        val targetBg = when (word.status) {
                            WordAlignmentStatus.ACTIVE -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                            WordAlignmentStatus.RECOGNIZED -> extended.statusActiveBg
                            WordAlignmentStatus.OMITTED,
                            WordAlignmentStatus.WRONG_WORD -> MaterialTheme.colorScheme.errorContainer
                            WordAlignmentStatus.NEEDS_ATTENTION -> extended.statusPlannedBg
                            WordAlignmentStatus.UNCERTAIN -> MaterialTheme.colorScheme.surfaceContainerHigh
                            WordAlignmentStatus.PENDING -> Color.Transparent
                        }
                        val targetFg = when (word.status) {
                            WordAlignmentStatus.ACTIVE -> MaterialTheme.colorScheme.onPrimaryContainer
                            WordAlignmentStatus.RECOGNIZED -> extended.statusActiveText
                            WordAlignmentStatus.OMITTED,
                            WordAlignmentStatus.WRONG_WORD -> MaterialTheme.colorScheme.onErrorContainer
                            WordAlignmentStatus.NEEDS_ATTENTION -> extended.statusPlannedText
                            WordAlignmentStatus.UNCERTAIN -> MaterialTheme.colorScheme.onSurfaceVariant
                            WordAlignmentStatus.PENDING -> MaterialTheme.colorScheme.onSurface
                        }
                        val targetBorder = when (word.status) {
                            WordAlignmentStatus.ACTIVE -> MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
                            WordAlignmentStatus.RECOGNIZED -> extended.statusActiveText.copy(alpha = 0.35f)
                            WordAlignmentStatus.OMITTED,
                            WordAlignmentStatus.WRONG_WORD -> MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
                            WordAlignmentStatus.NEEDS_ATTENTION -> extended.statusPlannedText.copy(alpha = 0.6f)
                            else -> Color.Transparent
                        }

                        val bg by animateColorAsState(targetBg, tween(200), label = "w_bg_${word.globalIndex}")
                        val fg by animateColorAsState(targetFg, tween(200), label = "w_fg_${word.globalIndex}")
                        val borderCol by animateColorAsState(targetBorder, tween(200), label = "w_br_${word.globalIndex}")

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = bg,
                            border = BorderStroke(if (isErrorWord) 1.2.dp else 0.9.dp, borderCol),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onWordTapped(word) }
                                .testTag("word_chip_${word.ayahNumber}_${word.wordIndexInAyah}")
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = word.textArabicUthmani,
                                    style = quranArabicTextStyle(26f).copy(
                                        textDecoration = if (word.status == WordAlignmentStatus.OMITTED) {
                                            TextDecoration.LineThrough
                                        } else TextDecoration.None
                                    ),
                                    color = fg
                                )
                                if (word.status == WordAlignmentStatus.WRONG_WORD && !word.heardWordArabic.isNullOrBlank()) {
                                    Text(
                                        text = "Duyulan: ${word.heardWordArabic}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        maxLines = 1
                                    )
                                } else if (word.status == WordAlignmentStatus.OMITTED) {
                                    Text(
                                        text = "Atlandı",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Color Legend
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                HighlightLegendDot(color = extended.statusActiveText, label = "Doğru")
                HighlightLegendDot(color = MaterialTheme.colorScheme.error, label = "Hata / Atlama")
                HighlightLegendDot(color = extended.statusPlannedText, label = "Dikkat / Tecvid")
                HighlightLegendDot(color = MaterialTheme.colorScheme.onSurfaceVariant, label = "Belirsiz")
            }

            // Clean Result Banner
            if (lastResultWasClear && !lastResultSummaryTr.isNullOrBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = extended.statusActiveBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = extended.statusActiveText,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = lastResultSummaryTr,
                            style = MaterialTheme.typography.bodySmall,
                            color = extended.statusActiveText
                        )
                    }
                }
            }

            // Referee Verdict Telemetry Pill
            if (!refereeSummaryTr.isNullOrBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = extended.goldSubtleBg.copy(alpha = 0.72f),
                    border = BorderStroke(0.6.dp, extended.goldAccent.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = refereeSummaryTr,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            // Heard Transcript Comparison Strip
            if (!heardTranscriptArabic.isNullOrBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Algılanan Okuma (Cihaz İçi)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Text(
                                text = heardTranscriptArabic,
                                style = arabicTermTextStyle(20f),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            if (ayah.translationTurkish.isNotBlank()) {
                Text(
                    text = ayah.translationTurkish,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onPlayReference,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("play_ref_audio_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.VolumeUp,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isPlayingReference) "Durdur" else "Kâriyi Dinle")
                }
                OutlinedButton(
                    onClick = onRepeatAyah,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("repeat_ayah_btn")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Replay,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Tekrar Oku")
                }
                TextButton(
                    onClick = onAskGuidance,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("ask_guidance_btn")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Hocaya Sor")
                }
            }
        }
    }
}

@Composable
private fun HighlightLegendDot(
    color: Color,
    label: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Surface(
            modifier = Modifier.size(8.dp),
            shape = CircleShape,
            color = color
        ) {}
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun FindingCard(
    finding: RecitationFinding,
    isHighlighted: Boolean = false,
    onListenReference: () -> Unit,
    onRepeatAyah: () -> Unit,
    onAskTeacher: () -> Unit
) {
    val extended = MurshidThemeTokens.extended
    val (bg, fg, icon) = when (finding.category) {
        FindingCategory.CORRECT_RECITATION -> Triple(
            extended.statusActiveBg,
            extended.statusActiveText,
            Icons.Outlined.CheckCircle
        )
        FindingCategory.CONFIRMED_TEXTUAL_MISTAKE -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            Icons.Outlined.ErrorOutline
        )
        FindingCategory.POSSIBLE_PRONUNCIATION_MISTAKE -> Triple(
            extended.statusPlannedBg,
            extended.statusPlannedText,
            Icons.Outlined.RecordVoiceOver
        )
        FindingCategory.POTENTIAL_TAJWEED_MISTAKE -> Triple(
            extended.statusPlannedBg,
            extended.statusPlannedText,
            Icons.Outlined.WarningAmber
        )
        FindingCategory.UNCERTAIN_AUDIO -> Triple(
            MaterialTheme.colorScheme.surfaceContainerHigh,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.AutoMirrored.Outlined.HelpOutline
        )
        FindingCategory.BACKGROUND_NOISE -> Triple(
            MaterialTheme.colorScheme.surfaceContainerHigh,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Outlined.GraphicEq
        )
        FindingCategory.INCOMPLETE_ANALYSIS -> Triple(
            MaterialTheme.colorScheme.surfaceContainerHigh,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Outlined.Info
        )
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("finding_card_${finding.category.name.lowercase()}"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(
            width = if (isHighlighted) 1.6.dp else 0.75.dp,
            color = if (isHighlighted) fg else fg.copy(alpha = 0.35f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(shape = RoundedCornerShape(8.dp), color = bg) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(imageVector = icon, contentDescription = null, tint = fg, modifier = Modifier.size(14.dp))
                        Text(
                            text = finding.category.shortLabelTr,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = fg
                        )
                    }
                }
                Text(
                    text = "${finding.ayahNumber}. Ayet" + (finding.wordIndex?.let { " • $it. kelime" } ?: ""),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Expected vs Heard Arabic comparison when available
            if (!finding.expectedWordArabic.isNullOrBlank() || !finding.heardWordArabic.isNullOrBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!finding.expectedWordArabic.isNullOrBlank()) {
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = MaterialTheme.shapes.small,
                            color = extended.statusActiveBg.copy(alpha = 0.7f)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Doğrusu",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extended.statusActiveText
                                )
                                Text(
                                    text = finding.expectedWordArabic,
                                    style = arabicTermTextStyle(21f),
                                    color = extended.statusActiveText,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                    if (!finding.heardWordArabic.isNullOrBlank()) {
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Duyulan",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = finding.heardWordArabic,
                                    style = arabicTermTextStyle(21f),
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }

            Text(
                text = finding.titleTr,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = finding.explanationTr,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Düzeltme Önerisi: ${finding.correctionTipTr}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = finding.sourceLabelTr,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(onClick = onListenReference) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.VolumeUp,
                            contentDescription = "Kâri sesini dinle",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onRepeatAyah) {
                        Icon(
                            imageVector = Icons.Outlined.Replay,
                            contentDescription = "Ayeti tekrar oku",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onAskTeacher) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                            contentDescription = "Hocaya sor",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun TeacherGuidanceCard(
    streamText: String,
    isResponding: Boolean,
    messages: List<TeacherChatMessage>,
    onQuickQuestion: (String) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Kur'an Hocası Rehberliği",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (isResponding || streamText.isNotBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = streamText.ifBlank { "Hoca değerlendirmesi hazırlanıyor..." },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (messages.isNotEmpty()) {
                val recent = messages.takeLast(3)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    recent.forEach { msg ->
                        val prefix = when (msg.role) {
                            TeacherMessageRole.TEACHER -> "Hoca: "
                            TeacherMessageRole.LEARNER -> "Siz: "
                            TeacherMessageRole.SYSTEM -> "Sistem: "
                        }
                        Text(
                            text = "$prefix${msg.textTr}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (msg.role == TeacherMessageRole.SYSTEM) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = false,
                    onClick = { onQuickQuestion("Bu ayette en sık yapılan okuma hataları nelerdir?") },
                    label = { Text("Sık Hatalar") }
                )
                FilterChip(
                    selected = false,
                    onClick = { onQuickQuestion("Bu ayeti tecvid kurallarına dikkat ederek nasıl çalışmalıyım?") },
                    label = { Text("Nasıl Çalışmalıyım?") }
                )
                FilterChip(
                    selected = false,
                    onClick = { onQuickQuestion("Zorlandığım kelimeler için pratik önerir misiniz?") },
                    label = { Text("Pratik Öner") }
                )
            }
        }
    }
}
