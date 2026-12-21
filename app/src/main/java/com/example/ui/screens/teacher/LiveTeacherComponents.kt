package com.example.ui.screens.teacher

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.domain.model.AlignedQuranWord
import com.example.domain.model.AnalysisMode
import com.example.domain.model.FindingCategory
import com.example.domain.model.RecitationFinding
import com.example.domain.model.TeacherChatMessage
import com.example.domain.model.TeacherMessageRole
import com.example.domain.model.WordAlignmentStatus
import com.example.ui.theme.MurshidThemeTokens
import com.example.ui.theme.quranArabicTextStyle

internal fun formatRecitationTime(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return String.format("%02d:%02d", mins, secs)
}

@Composable
internal fun AnalysisModeSwitcher(
    selectedMode: AnalysisMode,
    onModeSelected: (AnalysisMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = MurshidThemeTokens.extended
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AnalysisMode.entries.forEach { mode ->
                    val isSelected = mode == selectedMode
                    val icon = if (mode == AnalysisMode.FIREBASE_AI_LOGIC) {
                        Icons.Outlined.AutoAwesome
                    } else {
                        Icons.Outlined.Science
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(MaterialTheme.shapes.small)
                            .clickable { onModeSelected(mode) }
                            .testTag(
                                if (mode == AnalysisMode.FIREBASE_AI_LOGIC) "mode_real_ai"
                                else "mode_ui_mock"
                            ),
                        shape = MaterialTheme.shapes.small,
                        color = if (isSelected) {
                            if (mode == AnalysisMode.FIREBASE_AI_LOGIC) MaterialTheme.colorScheme.primary
                            else extended.statusPlannedBg
                        } else {
                            Color.Transparent
                        },
                        border = BorderStroke(
                            width = if (isSelected) 1.dp else 0.75.dp,
                            color = if (isSelected) {
                                if (mode == AnalysisMode.FIREBASE_AI_LOGIC) MaterialTheme.colorScheme.primary
                                else extended.statusPlannedText
                            } else {
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                            }
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = if (isSelected) {
                                    if (mode == AnalysisMode.FIREBASE_AI_LOGIC) MaterialTheme.colorScheme.onPrimary
                                    else extended.statusPlannedText
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = mode.shortLabelTr,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = if (isSelected) {
                                    if (mode == AnalysisMode.FIREBASE_AI_LOGIC) MaterialTheme.colorScheme.onPrimary
                                    else extended.statusPlannedText
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }
            Text(
                text = selectedMode.descriptionTr,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AlFatihaRangeSelector(
    selectedStart: Int,
    selectedEnd: Int,
    onSelectRange: (Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val ranges = listOf(
        Triple(1, 7, "1–7 (Tümü)"),
        Triple(1, 4, "1–4. Ayet"),
        Triple(5, 7, "5–7. Ayet"),
        Triple(1, 1, "1. Ayet"),
        Triple(6, 7, "6–7. Ayet")
    )
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        ranges.forEach { (start, end, label) ->
            val selected = selectedStart == start && selectedEnd == end
            FilterChip(
                selected = selected,
                onClick = { onSelectRange(start, end) },
                label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                modifier = Modifier.testTag("range_chip_${start}_$end")
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WordHighlightedArabicVerse(
    words: List<AlignedQuranWord>,
    onWordClick: (AlignedQuranWord) -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = MurshidThemeTokens.extended
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                words.forEach { word ->
                    val (targetBg, targetText, targetBorder) = when (word.status) {
                        WordAlignmentStatus.ACTIVE -> Triple(
                            extended.goldAccent.copy(alpha = 0.26f),
                            MaterialTheme.colorScheme.onSurface,
                            extended.goldAccent
                        )
                        WordAlignmentStatus.RECOGNIZED -> Triple(
                            extended.statusActiveBg.copy(alpha = 0.85f),
                            extended.statusActiveText,
                            extended.statusActiveText.copy(alpha = 0.35f)
                        )
                        WordAlignmentStatus.NEEDS_ATTENTION -> Triple(
                            extended.statusPlannedBg,
                            extended.statusPlannedText,
                            extended.statusPlannedText.copy(alpha = 0.6f)
                        )
                        WordAlignmentStatus.UNCERTAIN -> Triple(
                            extended.statusInfraBg,
                            extended.statusInfraText,
                            extended.statusInfraText.copy(alpha = 0.45f)
                        )
                        WordAlignmentStatus.PENDING -> Triple(
                            Color.Transparent,
                            MaterialTheme.colorScheme.onSurface,
                            Color.Transparent
                        )
                    }

                    val bg by animateColorAsState(targetBg, tween(220), label = "word_bg")
                    val textColor by animateColorAsState(targetText, tween(220), label = "word_fg")
                    val borderColor by animateColorAsState(targetBorder, tween(220), label = "word_border")

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = bg,
                        border = if (targetBorder != Color.Transparent) {
                            BorderStroke(1.1.dp, borderColor)
                        } else null,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onWordClick(word) }
                    ) {
                        Text(
                            text = word.textArabicUthmani,
                            style = quranArabicTextStyle(33f),
                            color = textColor,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        // Crisp Word Highlight Legend
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            HighlightLegendDot(color = extended.goldAccent, label = "Aktif")
            HighlightLegendDot(color = extended.statusActiveText, label = "Okundu")
            HighlightLegendDot(color = extended.statusPlannedText, label = "Dikkat")
            HighlightLegendDot(color = extended.statusInfraText, label = "Belirsiz")
        }
    }
}

@Composable
private fun HighlightLegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color = color, shape = RoundedCornerShape(50))
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun RecitationFindingCard(
    finding: RecitationFinding,
    onListenReference: () -> Unit,
    onRepeatAyah: () -> Unit,
    onAskTeacher: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = MurshidThemeTokens.extended
    val (bg, fg, icon) = findingStyle(finding.category, extended)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("finding_card_${finding.category.name}"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(0.9.dp, fg.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = bg
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = fg,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = finding.category.shortLabelTr,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = fg
                        )
                    }
                }
                Text(
                    text = "${formatRecitationTime(finding.timestampSeconds)} • ${finding.surahNumber}:${finding.ayahNumber}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (finding.isMockData) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = extended.statusPlannedBg
                ) {
                    Text(
                        text = "TEST / SİMÜLASYON VERİSİ — Gerçek ses analizi değildir",
                        style = MaterialTheme.typography.labelSmall,
                        color = extended.statusPlannedText,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = finding.titleTr,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (!finding.wordArabic.isNullOrBlank()) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Text(
                            text = finding.wordArabic,
                            style = quranArabicTextStyle(22f),
                            color = extended.goldAccent,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }
            }

            Text(
                text = finding.explanationTr,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (finding.category.isConfirmedMistake) {
                            "Düzeltme Önerisi"
                        } else {
                            "Nazik Çalışma Önerisi (${finding.confidenceLabelTr})"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = finding.correctionTipTr,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    finding.ruleNameTr?.let { rule ->
                        Text(
                            text = "İlgili konu: $rule",
                            style = MaterialTheme.typography.labelSmall,
                            color = extended.goldAccent
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onListenReference,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Dinle", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = onRepeatAyah,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Replay,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Tekrar Et", style = MaterialTheme.typography.labelMedium)
                }
                TextButton(onClick = onAskTeacher) {
                    Text("Sor", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
internal fun TeacherGuidanceCard(
    streamText: String,
    isResponding: Boolean,
    isMockMode: Boolean,
    messages: List<TeacherChatMessage>,
    onAskGuidance: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = MurshidThemeTokens.extended
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Psychology,
                        contentDescription = null,
                        tint = extended.goldAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (isMockMode) "AI Hoca Rehberliği (UI Test)" else "AI Hoca Rehberliği",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                if (isResponding) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                }
            }

            if (streamText.isNotBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = extended.statusActiveBg.copy(alpha = 0.45f)
                ) {
                    Text(
                        text = streamText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    )
                }
            } else if (messages.isEmpty()) {
                Text(
                    text = "Bu ayeti nasıl daha sakin ve doğru okuyabileceğinize dair nazik bir rehberlik almak için aşağıdaki düğmeye dokunabilirsiniz.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            val recentNotes = messages.filter { it.role == TeacherMessageRole.SYSTEM }.takeLast(1)
            recentNotes.forEach { sys ->
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = sys.textTr,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onAskGuidance(null) },
                    enabled = !isResponding,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ask_teacher_tip_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Ayet Rehberliği Al", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = {
                        onAskGuidance("Bu ayette harfleri ve duraklamaları çalışırken nelere dikkat etmeliyim?")
                    },
                    enabled = !isResponding,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Nasıl Çalışmalıyım?", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun findingStyle(
    category: FindingCategory,
    extended: com.example.ui.theme.MurshidExtendedColors
): Triple<Color, Color, ImageVector> {
    return when (category) {
        FindingCategory.CONFIRMED_TEXTUAL_MISTAKE -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            Icons.Outlined.WarningAmber
        )
        FindingCategory.POSSIBLE_PRONUNCIATION_MISTAKE -> Triple(
            extended.statusPlannedBg,
            extended.statusPlannedText,
            Icons.Outlined.HelpOutline
        )
        FindingCategory.POTENTIAL_TAJWEED_MISTAKE -> Triple(
            extended.statusPlannedBg,
            extended.goldAccent,
            Icons.Outlined.Psychology
        )
        FindingCategory.UNCERTAIN_AUDIO -> Triple(
            extended.statusInfraBg,
            extended.statusInfraText,
            Icons.Outlined.HelpOutline
        )
        FindingCategory.BACKGROUND_NOISE -> Triple(
            extended.statusInfraBg,
            extended.statusInfraText,
            Icons.Outlined.GraphicEq
        )
        FindingCategory.INCOMPLETE_ANALYSIS -> Triple(
            extended.statusActiveBg,
            extended.statusActiveText,
            Icons.Outlined.HourglassEmpty
        )
    }
}

@Composable
internal fun SessionEmptyFindingsCard(isMockMode: Boolean) {
    val extended = MurshidThemeTokens.extended
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.CheckCircle,
                contentDescription = null,
                tint = extended.statusActiveText,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = if (isMockMode) {
                    "UI Test / Demo modunda Başlat'a dokunarak 6 kategorili örnek geri bildirim akışını inceleyebilirsiniz."
                } else {
                    "Henüz bulgu yok. Oturumu başlatıp okuduğunuzda ses bölümleri zaman damgasıyla burada listelenir. Belirsiz sonuçlar asla kesin hata sayılmaz."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
