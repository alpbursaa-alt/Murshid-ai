package com.example.ui.screens.memorization

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.MemorizationEntry
import com.example.domain.model.MemorizationHistoryRecord
import com.example.domain.model.MemorizationStatus
import com.example.domain.model.RevisionCalendarDay
import com.example.ui.theme.MurshidThemeTokens
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
internal fun MemorizationHistoryView(
    history: List<MemorizationHistoryRecord>,
    onSeedSampleData: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = MurshidThemeTokens.extended
    val formatter = remember { SimpleDateFormat("d MMM HH:mm", Locale.forLanguageTag("tr-TR")) }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (history.isEmpty()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.History, contentDescription = null)
                            Text("Henüz ezber geçmişi yok", style = MaterialTheme.typography.titleSmall)
                        }
                        Text(
                            text = "Tamamladığınız gizli ayet testleri, kelime tamamlama egzersizleri ve rastgele devam sınavları Room veritabanında burada saklanır.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = onSeedSampleData) {
                            Icon(Icons.Outlined.Science, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Örnek Test Kayıtları Ekle")
                        }
                    }
                }
            }
        } else {
            items(history, key = { it.id }) { rec ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${rec.surahNameTurkish} ${rec.startAyah}–${rec.endAyah} • ${rec.sessionTypeLabelTr}",
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (rec.accuracyPercent >= 80) extended.statusActiveBg
                                else extended.statusPlannedBg
                            ) {
                                Text(
                                    text = "%${rec.accuracyPercent}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (rec.accuracyPercent >= 80) extended.statusActiveText
                                    else extended.statusPlannedText,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        if (rec.isSampleData) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = extended.statusPlannedBg
                            ) {
                                Text(
                                    text = "TEST / ÖRNEK KAYIT — Gerçek oturum verisi değildir",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extended.statusPlannedText,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Text(
                            text = "Mod: ${rec.learningMode.titleTr} • ${rec.correctCount}/${rec.totalItems} doğru • ${rec.durationSeconds} sn",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Metin hatası: ${rec.textualMistakeCount} • Belirsiz telaffuz: ${rec.uncertainPronunciationCount} • ${formatter.format(Date(rec.timestampMillis))}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!rec.notesTr.isNullOrBlank()) {
                            Text(
                                text = rec.notesTr,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
internal fun RevisionCalendarView(
    days: List<RevisionCalendarDay>,
    selectedDayOffset: Int,
    allEntries: List<MemorizationEntry>,
    history: List<MemorizationHistoryRecord>,
    onSelectDay: (Int) -> Unit,
    onReviewEntry: (MemorizationEntry) -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = MurshidThemeTokens.extended
    val dayMillis = 24L * 60L * 60L * 1000L
    val todayStart = remember {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val selectedStart = todayStart + (selectedDayOffset * dayMillis)
    val selectedEnd = selectedStart + dayMillis

    val scheduledForDay = allEntries.filter {
        it.status != MemorizationStatus.NEW && it.nextReviewAtMillis in selectedStart until selectedEnd
    }
    val completedForDay = history.filter { it.timestampMillis in selectedStart until selectedEnd }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "14 Günlük Tekrar Takvimi",
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = "Planlanan tekrarlar ve tamamlanan oturumlar yerel veritabanından hesaplanır.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(days, key = { it.epochDay }) { day ->
                    val isSelected = day.epochDay.toInt() == selectedDayOffset
                    Surface(
                        modifier = Modifier
                            .width(62.dp)
                            .heightIn(min = 82.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .clickable { onSelectDay(day.epochDay.toInt()) },
                        shape = MaterialTheme.shapes.medium,
                        color = when {
                            isSelected -> MaterialTheme.colorScheme.primary
                            day.isToday -> MaterialTheme.colorScheme.primaryContainer
                            else -> MaterialTheme.colorScheme.surfaceContainerLowest
                        },
                        border = BorderStroke(
                            width = if (day.isToday || isSelected) 1.dp else 0.75.dp,
                            color = if (day.weakDueCount > 0 && !isSelected) MaterialTheme.colorScheme.error
                            else extended.goldAccent.copy(alpha = 0.55f)
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = day.dayLabelTr,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = day.dayOfMonth.toString(),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurface
                            )
                            val badgeText = when {
                                day.scheduledCount > 0 -> "${day.scheduledCount} plan"
                                day.completedCount > 0 -> "${day.completedCount} ✓"
                                else -> "—"
                            }
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    isSelected -> extended.goldAccent
                                    day.scheduledCount > 0 -> extended.goldAccent
                                    day.completedCount > 0 -> extended.statusActiveText
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Seçili Günde Planlanan Tekrarlar (${scheduledForDay.size})",
                style = MaterialTheme.typography.titleMedium
            )
        }

        if (scheduledForDay.isEmpty()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Bu gün için planlanmış tekrar ayeti bulunmuyor.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(scheduledForDay, key = { "sch_${it.surahNumber}_${it.ayahNumber}" }) { entry ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { onReviewEntry(entry) },
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(0.75.dp, extended.goldAccent.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "${entry.surahNameTurkish} ${entry.ayahNumber}. Ayet",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "${entry.status.labelTr} • Güven %${(entry.confidence * 100).toInt()} • ${entry.intervalDays} gün",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "Çalış",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        item {
            Text(
                text = "Tamamlanan Oturumlar (${completedForDay.size})",
                style = MaterialTheme.typography.titleMedium
            )
        }

        if (completedForDay.isEmpty()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Bu gün için tamamlanmış oturum kaydı yok.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(completedForDay, key = { "done_${it.id}" }) { rec ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = extended.statusActiveBg.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "${rec.surahNameTurkish} ${rec.startAyah}–${rec.endAyah}",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "${rec.sessionTypeLabelTr}${if (rec.isSampleData) " [TEST]" else ""}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "%${rec.accuracyPercent}",
                            style = MaterialTheme.typography.labelLarge,
                            color = extended.statusActiveText
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}
