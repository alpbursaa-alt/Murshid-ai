package com.example.ui.screens.home

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.PracticeSession
import com.example.domain.model.PracticeType
import com.example.ui.theme.MurshidThemeTokens
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

internal fun personalizedTurkishGreeting(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when (hour) {
        in 5..11 -> "Hayırlı sabahlar"
        in 12..17 -> "Hayırlı günler"
        in 18..22 -> "Hayırlı akşamlar"
        else -> "Hayırlı geceler"
    }
}

@Composable
internal fun ContinueActionPair(
    onContinueRecitation: () -> Unit,
    onContinueMemorization: () -> Unit,
    dueReviewCount: Int,
    modifier: Modifier = Modifier
) {
    val extended = MurshidThemeTokens.extended
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ResumeActionCard(
            title = "Tilavete Devam",
            subtitle = "Canlı Kur'an Hocası",
            icon = Icons.Outlined.Mic,
            accentColor = MaterialTheme.colorScheme.primary,
            badgeText = null,
            onClick = onContinueRecitation,
            modifier = Modifier
                .weight(1f)
                .testTag("home_continue_recitation")
        )
        ResumeActionCard(
            title = "Ezbere Devam",
            subtitle = if (dueReviewCount > 0) "$dueReviewCount tekrar bekliyor" else "Hıfz Koçu & Tekrar",
            icon = Icons.Outlined.Psychology,
            accentColor = extended.goldAccent,
            badgeText = if (dueReviewCount > 0) dueReviewCount.toString() else null,
            onClick = onContinueMemorization,
            modifier = Modifier
                .weight(1f)
                .testTag("home_continue_memorization")
        )
    }
}

@Composable
private fun ResumeActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    badgeText: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .heightIn(min = 82.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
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
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(19.dp)
                    )
                }
                if (badgeText != null) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = accentColor.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = accentColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun DailyGoalsCard(
    todayReadingMinutes: Int,
    targetReadingMinutes: Int,
    memorizedAyahCount: Int,
    dailyVersesTarget: Int,
    dueReviewCount: Int,
    completedTajweedCount: Int,
    totalTajweedCount: Int,
    streakDays: Int,
    onEditGoals: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = MurshidThemeTokens.extended
    val rawReading = (todayReadingMinutes.toFloat() / targetReadingMinutes.coerceAtLeast(1)).coerceIn(0f, 1f)
    val rawTajweed = (completedTajweedCount.toFloat() / totalTajweedCount.coerceAtLeast(1)).coerceIn(0f, 1f)

    val readingProgress by animateFloatAsState(
        targetValue = rawReading,
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "home_reading_progress"
    )
    val tajweedProgress by animateFloatAsState(
        targetValue = rawTajweed,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "home_tajweed_progress"
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Günlük Öğrenme Hedefleri",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (streakDays > 0) "$streakDays günlük düzenli seri devam ediyor" else "Bugünkü ilk çalışmanı başlat",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (streakDays > 0) extended.goldAccent else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onEditGoals,
                    modifier = Modifier.testTag("edit_goals_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = "Günlük hedefleri düzenle",
                        tint = extended.goldAccent,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            // Daily Quran Reading Progress
            AnimatedProgressRow(
                label = "Günlük Kur'an Hedefi",
                valueLabel = "$todayReadingMinutes / $targetReadingMinutes dk",
                progress = readingProgress,
                barColor = MaterialTheme.colorScheme.primary
            )

            // Tajweed Learning Progress
            AnimatedProgressRow(
                label = "Tecvid Müfredatı İlerlemesi",
                valueLabel = "$completedTajweedCount / $totalTajweedCount ders (%${(rawTajweed * 100).toInt()})",
                progress = tajweedProgress,
                barColor = extended.goldAccent
            )

            // Mini metrics strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HomeMetricTile(
                    label = "Ezberlenen",
                    value = "$memorizedAyahCount ayet",
                    hint = "Hedef: $dailyVersesTarget/gün",
                    modifier = Modifier.weight(1f)
                )
                HomeMetricTile(
                    label = "Tekrar",
                    value = "$dueReviewCount ayet",
                    hint = if (dueReviewCount > 0) "Bugün planlı" else "Güncel",
                    modifier = Modifier.weight(1f)
                )
                HomeMetricTile(
                    label = "Seri",
                    value = "$streakDays gün",
                    hint = "Düzenli çalışma",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun AnimatedProgressRow(
    label: String,
    valueLabel: String,
    progress: Float,
    barColor: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelLarge,
                color = barColor,
                maxLines = 1
            )
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = barColor,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeCap = StrokeCap.Round
        )
    }
}

@Composable
internal fun HomeMetricTile(
    label: String,
    value: String,
    hint: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = hint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun DailyRevisionReminderCard(
    dueReviewCount: Int,
    onOpenMemorization: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = MurshidThemeTokens.extended
    val hasDue = dueReviewCount > 0
    val bgColor = if (hasDue) extended.statusPlannedBg.copy(alpha = 0.65f) else extended.statusActiveBg.copy(alpha = 0.55f)
    val accent = if (hasDue) extended.goldAccent else extended.statusActiveText

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onOpenMemorization)
            .testTag("home_revision_reminder_card"),
        shape = MaterialTheme.shapes.medium,
        color = bgColor,
        border = BorderStroke(0.75.dp, accent.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (hasDue) Icons.Outlined.NotificationsActive else Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (hasDue) "Günlük Tekrar Hatırlatması" else "Tekrarlar Güncel",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (hasDue) {
                        "$dueReviewCount ayet aralıklı tekrar takviminde seni bekliyor."
                    } else {
                        "Bugün için vadesi gelmiş ezber tekrarı bulunmuyor."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = "Hıfz Koçuna git",
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
internal fun RecentActivitySection(
    sessions: List<PracticeSession>,
    onSeeAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dateFormat = remember { SimpleDateFormat("d MMM, HH:mm", Locale.forLanguageTag("tr-TR")) }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Son Etkinlikler",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            TextButton(onClick = onSeeAll) {
                Text("Tümünü Gör")
            }
        }

        if (sessions.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "Henüz kayıtlı oturum yok. Okuma, ezber, canlı hoca veya tecvid dersi tamamladıkça burada görünür.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            sessions.take(4).forEach { session ->
                val icon = when (session.type) {
                    PracticeType.READING -> Icons.AutoMirrored.Outlined.MenuBook
                    PracticeType.MEMORIZATION -> Icons.Outlined.Psychology
                    PracticeType.TAJWEED -> Icons.Outlined.AutoAwesome
                    PracticeType.LIVE_MONITOR -> Icons.Outlined.Mic
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = session.notesTr ?: session.type.labelTr,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${session.type.labelTr} • ${dateFormat.format(Date(session.timestampMillis))}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Text(
                                text = "${session.durationMinutes} dk",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun EditDailyGoalsDialog(
    initialMinutes: Int,
    initialVerses: Int,
    initialTajweed: Int,
    onDismiss: () -> Unit,
    onSave: (Int, Int, Int) -> Unit
) {
    var minutes by remember { mutableFloatStateOf(initialMinutes.toFloat()) }
    var verses by remember { mutableFloatStateOf(initialVerses.toFloat()) }
    var tajweed by remember { mutableFloatStateOf(initialTajweed.toFloat()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Günlük Hedefleri Güncelle", style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column {
                    Text("Tilavet Süresi: ${minutes.toInt()} dk", style = MaterialTheme.typography.labelLarge)
                    Slider(value = minutes, onValueChange = { minutes = it }, valueRange = 5f..90f)
                }
                Column {
                    Text("Ezber Ayet Hedefi: ${verses.toInt()} ayet", style = MaterialTheme.typography.labelLarge)
                    Slider(value = verses, onValueChange = { verses = it }, valueRange = 1f..20f)
                }
                Column {
                    Text("Tecvid Dersi: ${tajweed.toInt()} ders", style = MaterialTheme.typography.labelLarge)
                    Slider(value = tajweed, onValueChange = { tajweed = it }, valueRange = 1f..5f)
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(minutes.toInt(), verses.toInt(), tajweed.toInt()) }) {
                Text("Kaydet")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Vazgeç")
            }
        }
    )
}
