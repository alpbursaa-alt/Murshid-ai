package com.example.ui.screens.memorization

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.OfflinePin
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.HifzSubScreen
import com.example.domain.model.MemorizationEntry
import com.example.domain.model.MemorizationPlan
import com.example.domain.model.MemorizationStatus
import com.example.domain.model.MistakeType
import com.example.ui.components.ManuscriptDivider
import com.example.ui.theme.MurshidThemeTokens

@Composable
internal fun HifzDashboardView(
    state: MemorizationUiState,
    allEntries: List<MemorizationEntry>,
    dueReviews: List<MemorizationEntry>,
    weakEntries: List<MemorizationEntry>,
    plans: List<MemorizationPlan>,
    onNavigate: (HifzSubScreen) -> Unit,
    onOpenVoiceTeacher: () -> Unit,
    onStartPlan: (MemorizationPlan) -> Unit,
    onTogglePlan: (MemorizationPlan) -> Unit,
    onDeletePlan: (Long) -> Unit,
    onSeedSampleData: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = MurshidThemeTokens.extended
    val memorizedCount = allEntries.count { it.status == MemorizationStatus.MEMORIZED }
    val avgAccuracy = allEntries.filter { it.totalAttempts > 0 }
        .map { it.accuracyPercent }
        .takeIf { it.isNotEmpty() }
        ?.average()?.toInt() ?: 0

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Offline & Verified Source Pill
        item {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = extended.statusActiveBg.copy(alpha = 0.7f),
                border = BorderStroke(0.75.dp, extended.statusActiveText.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.OfflinePin,
                        contentDescription = null,
                        tint = extended.statusActiveText,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Çevrimdışı Hazır • Tüm Kur'an metinleri doğrulanmış yerel veritabanından okunur.",
                        style = MaterialTheme.typography.bodySmall,
                        color = extended.statusActiveText
                    )
                }
            }
        }

        // Key Metrics Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatMetricTile(
                    label = "Bekleyen",
                    value = dueReviews.size.toString(),
                    accent = extended.goldAccent,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigate(HifzSubScreen.DAILY_REVISIONS) }
                )
                StatMetricTile(
                    label = "Zayıf Ayet",
                    value = weakEntries.size.toString(),
                    accent = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigate(HifzSubScreen.DAILY_REVISIONS) }
                )
                StatMetricTile(
                    label = "Ezberlenen",
                    value = memorizedCount.toString(),
                    accent = extended.statusActiveText,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigate(HifzSubScreen.HISTORY) }
                )
                StatMetricTile(
                    label = "Doğruluk",
                    value = "%$avgAccuracy",
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigate(HifzSubScreen.HISTORY) }
                )
            }
        }

        // Visual Memorization Mastery Ring Card
        item {
            HifzProgressOverviewCard(
                totalTracked = allEntries.size,
                memorizedCount = memorizedCount,
                dueCount = dueReviews.size,
                weakCount = weakEntries.size,
                avgAccuracyPercent = avgAccuracy
            )
        }

        // Active Surah Summary Hero Card
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Aktif Çalışma Aralığı",
                        style = MaterialTheme.typography.labelLarge,
                        color = extended.goldAccent
                    )
                    Text(
                        text = "${state.selectedSurahNameTr} Suresi (${state.startAyah}–${state.endAyah}. Ayetler)",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Text(
                        text = "Akıllı aralıklı tekrar, kademeli ipucu, kelime tamamlama ve canlı sesli test ile ezberini sağlamlaştır.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onNavigate(HifzSubScreen.HIDDEN_TEST) },
                            border = BorderStroke(1.dp, extended.goldAccent),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("hifz_start_hidden_test")
                        ) {
                            Text(
                                text = "Oturuma Başla",
                                color = MaterialTheme.colorScheme.onPrimary,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenVoiceTeacher,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("hifz_voice_test_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Mic,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Sesli Test",
                                color = MaterialTheme.colorScheme.onPrimary,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }
        }

        // Quick Module Tiles
        item {
            Text(
                text = "Çalışma Araçları",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HifzActionTile(
                        title = "Günlük Tekrarlar",
                        subtitle = "${dueReviews.size} ayet bekliyor",
                        icon = Icons.Outlined.Schedule,
                        onClick = { onNavigate(HifzSubScreen.DAILY_REVISIONS) },
                        modifier = Modifier.weight(1f).testTag("hifz_tile_revisions")
                    )
                    HifzActionTile(
                        title = "Yeni Oturum",
                        subtitle = "Aralık & plan kur",
                        icon = Icons.Outlined.AddCircleOutline,
                        onClick = { onNavigate(HifzSubScreen.NEW_SESSION) },
                        modifier = Modifier.weight(1f).testTag("hifz_tile_new_session")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HifzActionTile(
                        title = "Gizli Ayet Testi",
                        subtitle = "İpucu & kelime maske",
                        icon = Icons.Outlined.VisibilityOff,
                        onClick = { onNavigate(HifzSubScreen.HIDDEN_TEST) },
                        modifier = Modifier.weight(1f).testTag("hifz_tile_hidden")
                    )
                    HifzActionTile(
                        title = "Kelime Tamamlama",
                        subtitle = "Boşluk doldurma",
                        icon = Icons.Outlined.EditNote,
                        onClick = { onNavigate(HifzSubScreen.WORD_COMPLETION) },
                        modifier = Modifier.weight(1f).testTag("hifz_tile_words")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HifzActionTile(
                        title = "Rastgele & Geçiş",
                        subtitle = "Devam etme sınavı",
                        icon = Icons.Outlined.Shuffle,
                        onClick = { onNavigate(HifzSubScreen.RANDOM_AYAH_TEST) },
                        modifier = Modifier.weight(1f).testTag("hifz_tile_random")
                    )
                    HifzActionTile(
                        title = "Takvim & Geçmiş",
                        subtitle = "Plan ve kayıtlar",
                        icon = Icons.Outlined.CalendarMonth,
                        onClick = { onNavigate(HifzSubScreen.CALENDAR) },
                        modifier = Modifier.weight(1f).testTag("hifz_tile_calendar")
                    )
                }
                HifzActionTile(
                    title = "Ezber Geçmişi ve Hata Dağılımı",
                    subtitle = "Metin hataları ve belirsiz telaffuz notlarını incele",
                    icon = Icons.Outlined.History,
                    onClick = { onNavigate(HifzSubScreen.HISTORY) },
                    modifier = Modifier.fillMaxWidth().testTag("hifz_tile_history")
                )
            }
        }

        // Personalized Plans Section
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Kişisel Ezber Planları (${plans.size})",
                    style = MaterialTheme.typography.titleLarge
                )
                TextButton(onClick = { onNavigate(HifzSubScreen.NEW_SESSION) }) {
                    Text("+ Plan Ekle")
                }
            }
        }

        if (plans.isEmpty()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Henüz kişisel ezber planınız yok. 'Yeni Oturum' ekranından sure ve ayet aralığı belirleyerek plan oluşturabilirsiniz.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = onSeedSampleData) {
                            Icon(Icons.Outlined.Science, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Test İçin Örnek Plan & Geçmiş Ekle")
                        }
                    }
                }
            }
        } else {
            items(plans, key = { it.id }) { plan ->
                PlanCard(
                    plan = plan,
                    onStart = { onStartPlan(plan) },
                    onToggleActive = { onTogglePlan(plan) },
                    onDelete = { onDeletePlan(plan.id) }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
internal fun DailyRevisionListView(
    dueReviews: List<MemorizationEntry>,
    weakEntries: List<MemorizationEntry>,
    weakOnlyFilter: Boolean,
    onToggleWeakFilter: () -> Unit,
    onReviewEntry: (MemorizationEntry) -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = MurshidThemeTokens.extended
    val itemsToShow = if (weakOnlyFilter) weakEntries else (dueReviews + weakEntries).distinctBy {
        "${it.surahNumber}_${it.ayahNumber}"
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = !weakOnlyFilter,
                    onClick = { if (weakOnlyFilter) onToggleWeakFilter() },
                    label = { Text("Tümü (${dueReviews.size + weakEntries.size})") }
                )
                FilterChip(
                    selected = weakOnlyFilter,
                    onClick = { if (!weakOnlyFilter) onToggleWeakFilter() },
                    label = { Text("Zayıf Ayetler (${weakEntries.size})") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                )
            }
        }

        if (itemsToShow.isEmpty()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (weakOnlyFilter) {
                            "Zayıf olarak işaretlenmiş ayet bulunmuyor. Harika gidiyorsunuz!"
                        } else {
                            "Bugün için bekleyen tekrar kaydı yok. Yeni bir ezber oturumu başlattığınızda ayetler aralıklı tekrar takvimine eklenir."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(itemsToShow, key = { "${it.surahNumber}_${it.ayahNumber}" }) { entry ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { onReviewEntry(entry) },
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(
                        width = if (entry.isWeak) 1.dp else 0.75.dp,
                        color = if (entry.isWeak) MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                        else extended.goldAccent.copy(alpha = 0.45f)
                    )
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
                            Text(
                                text = "${entry.surahNameTurkish} Suresi, ${entry.ayahNumber}. Ayet",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (entry.isWeak) MaterialTheme.colorScheme.errorContainer
                                else extended.statusPlannedBg
                            ) {
                                Text(
                                    text = if (entry.isWeak) "Zayıf Ayet" else entry.status.labelTr,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (entry.isWeak) MaterialTheme.colorScheme.onErrorContainer
                                    else extended.statusPlannedText,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        LinearProgressIndicator(
                            progress = { entry.confidence.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(5.dp),
                            color = if (entry.isWeak) MaterialTheme.colorScheme.error else extended.statusActiveText,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Güven: %${(entry.confidence * 100).toInt()} • ${entry.successfulReps}✓ / ${entry.failedAttempts}✕ • Aralık: ${entry.intervalDays} gün",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Tekrarla",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (entry.lastMistakeType != MistakeType.NONE) {
                            Text(
                                text = "Son not: ${entry.lastMistakeType.labelTr}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (entry.lastMistakeType.isConfirmedTextual) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    extended.statusInfraText
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatMetricTile(
    label: String,
    value: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .heightIn(min = 72.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun HifzProgressOverviewCard(
    totalTracked: Int,
    memorizedCount: Int,
    dueCount: Int,
    weakCount: Int,
    avgAccuracyPercent: Int
) {
    val extended = MurshidThemeTokens.extended
    val targetSweep = (avgAccuracyPercent / 100f).coerceIn(0f, 1f)
    val animatedSweep by animateFloatAsState(
        targetValue = targetSweep,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "hifz_accuracy_ring"
    )
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val activeColor = MaterialTheme.colorScheme.primary

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier.size(84.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(84.dp)) {
                    val strokeWidth = 8.dp.toPx()
                    drawArc(
                        color = trackColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = if (avgAccuracyPercent >= 75) extended.statusActiveText else activeColor,
                        startAngle = -90f,
                        sweepAngle = animatedSweep * 360f,
                        useCenter = false,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "%$avgAccuracyPercent",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Başarı",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Ezber Dağılımı",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (totalTracked == 0) {
                        "İlk oturumdan sonra takip edilen ayet dağılımı ve doğruluk oranı burada görünür."
                    } else {
                        "Toplam $totalTracked ayet aralıklı tekrar motorunda takip ediliyor."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (totalTracked > 0) {
                    ManuscriptDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Ezber: $memorizedCount", style = MaterialTheme.typography.labelSmall, color = extended.statusActiveText)
                        Text("Tekrar: $dueCount", style = MaterialTheme.typography.labelSmall, color = extended.goldAccent)
                        Text("Zayıf: $weakCount", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun HifzActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = MurshidThemeTokens.extended
    Surface(
        modifier = modifier
            .heightIn(min = 76.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = extended.goldAccent,
                modifier = Modifier.size(22.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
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
private fun PlanCard(
    plan: MemorizationPlan,
    onStart: () -> Unit,
    onToggleActive: () -> Unit,
    onDelete: () -> Unit
) {
    val extended = MurshidThemeTokens.extended
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(0.75.dp, extended.goldAccent.copy(alpha = if (plan.isActive) 0.55f else 0.25f))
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = plan.titleTr, style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "${plan.surahNameTurkish} ${plan.startAyah}–${plan.endAyah} • Günde ${plan.dailyNewAyahs} yeni, ${plan.dailyRevisionTarget} tekrar",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = plan.isActive, onCheckedChange = { onToggleActive() })
            }
            if (plan.isSampleData) {
                Text(
                    text = "TEST / ÖRNEK PLAN VERİSİ",
                    style = MaterialTheme.typography.labelSmall,
                    color = extended.statusPlannedText
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(onClick = onStart) {
                    Icon(Icons.Outlined.PlayCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Çalış (${plan.preferredMode.titleTr})", style = MaterialTheme.typography.labelMedium)
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Planı sil",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}
