package com.example.ui.screens.progress

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.DailyStatPoint
import com.example.domain.model.FeatureStatus
import com.example.domain.model.PracticeSession
import com.example.domain.model.PracticeType
import com.example.ui.components.EmptyOrErrorStateCard
import com.example.ui.components.FeatureStatusBadge
import com.example.ui.components.ManuscriptDivider
import com.example.ui.theme.MurshidThemeTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgressDashboardScreen(
    viewModel: ProgressViewModel,
    onNavigate: (String) -> Unit,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val summary = state.summary
    val extended = MurshidThemeTokens.extended

    val readingGoalRatio = (summary.todayReadingMinutes.toFloat() /
        state.goal.dailyReadingMinutesTarget.coerceAtLeast(1)).coerceIn(0f, 1f)
    val tajweedRatio = (summary.completedTajweedCount.toFloat() /
        summary.totalTajweedCount.coerceAtLeast(1)).coerceIn(0f, 1f)

    Column(modifier = modifier.fillMaxSize()) {
        if (onBack != null) {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Gelişim Paneli", style = MaterialTheme.typography.titleLarge)
                        FeatureStatusBadge(status = FeatureStatus.IMPLEMENTED)
                    }
                }
            )
        }

        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 840.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (onBack == null) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Gelişim Paneli",
                                    style = MaterialTheme.typography.headlineLarge
                                )
                                FeatureStatusBadge(status = FeatureStatus.IMPLEMENTED)
                            }
                            Text(
                                text = "Yerel oturum, ezber ve tecvid kayıtlarınızdan hesaplanan özet",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Summary 2x2 Metrics Grid
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StatCard(
                                label = "Bugünkü Okuma",
                                value = "${summary.todayReadingMinutes} dk",
                                subtitle = "Hedef: ${state.goal.dailyReadingMinutesTarget} dk",
                                modifier = Modifier.weight(1f)
                            )
                            StatCard(
                                label = "Ezberlenen Ayet",
                                value = "${summary.memorizedAyahCount}",
                                subtitle = "${summary.dueReviewCount} tekrar bekliyor",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StatCard(
                                label = "Toplam Pratik",
                                value = "${summary.totalReadingMinutes} dk",
                                subtitle = "${summary.streakDays} gün seri",
                                modifier = Modifier.weight(1f)
                            )
                            StatCard(
                                label = "Tecvid Dersleri",
                                value = "${summary.completedTajweedCount} / ${summary.totalTajweedCount}",
                                subtitle = "%${(tajweedRatio * 100).toInt()} tamamlandı",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Goal & Curriculum Mastery Progress Card
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Hedef ve Müfredat Tamamlanması",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            AnimatedStatProgressBar(
                                label = "Günlük Tilavet Hedefi",
                                valueText = "${summary.todayReadingMinutes}/${state.goal.dailyReadingMinutesTarget} dk",
                                targetProgress = readingGoalRatio,
                                color = MaterialTheme.colorScheme.primary
                            )
                            AnimatedStatProgressBar(
                                label = "Tecvid Akademisi",
                                valueText = "${summary.completedTajweedCount}/${summary.totalTajweedCount} ders",
                                targetProgress = tajweedRatio,
                                color = extended.goldAccent
                            )
                        }
                    }
                }

                // Weekly Bar Chart with Target Line (Animated Canvas)
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Son 7 Gün Pratik Süresi",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Hedef: ${state.goal.dailyReadingMinutesTarget} dk",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extended.goldAccent
                                )
                            }
                            if (summary.weeklyPoints.all { it.minutes == 0 }) {
                                EmptyOrErrorStateCard(
                                    icon = Icons.Outlined.BarChart,
                                    titleTr = "Henüz Haftalık Veri Yok",
                                    messageTr = "Okuma, ezber, canlı hoca veya tecvid dersi tamamladıkça günlük çubuk grafik burada güncellenir."
                                )
                            } else {
                                WeeklyPracticeBarChart(
                                    points = summary.weeklyPoints,
                                    dailyTargetMinutes = state.goal.dailyReadingMinutesTarget,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                // Category Distribution Donut Chart
                item {
                    PracticeCategoryBreakdownCard(
                        sessions = summary.recentSessions
                    )
                }

                // Weak Areas & Revision Recommendations
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lightbulb,
                                contentDescription = null,
                                tint = extended.goldAccent,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Tekrar ve Çalışma Önerileri",
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                        ManuscriptDivider()
                    }
                }

                items(summary.recommendations) { rec ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .clickable { onNavigate(rec.targetRoute) },
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(0.75.dp, extended.goldAccent.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = rec.priorityLabelTr,
                                style = MaterialTheme.typography.labelSmall,
                                color = extended.goldAccent
                            )
                            Text(
                                text = rec.titleTr,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = rec.descriptionTr,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Practice History
                item {
                    Text(
                        text = "Son Çalışma Geçmişi",
                        style = MaterialTheme.typography.titleLarge
                    )
                }

                if (summary.recentSessions.isEmpty()) {
                    item {
                        EmptyOrErrorStateCard(
                            icon = Icons.Outlined.History,
                            titleTr = "Henüz Çalışma Kaydı Yok",
                            messageTr = "Kur'an okuma, ezber işaretleme, mikrofon pratiği veya tecvid dersi tamamladığınızda tüm kayıtlar burada listelenir."
                        )
                    }
                } else {
                    items(summary.recentSessions, key = { it.id }) { session ->
                        SessionHistoryCard(session = session)
                    }
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun AnimatedStatProgressBar(
    label: String,
    valueText: String,
    targetProgress: Float,
    color: Color
) {
    val animated by animateFloatAsState(
        targetValue = targetProgress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "stat_bar"
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = color)
        }
        LinearProgressIndicator(
            progress = { animated },
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeCap = StrokeCap.Round
        )
    }
}

@Composable
private fun StatCard(
    label: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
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
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1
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

@Composable
private fun WeeklyPracticeBarChart(
    points: List<DailyStatPoint>,
    dailyTargetMinutes: Int,
    modifier: Modifier = Modifier
) {
    val maxMinutes = maxOf(points.maxOfOrNull { it.minutes } ?: 0, dailyTargetMinutes, 10)
    val animFactor by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "bar_rise"
    )
    val barColor = MaterialTheme.colorScheme.primary
    val accentColor = MurshidThemeTokens.extended.goldAccent
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(136.dp)
        ) {
            if (points.isEmpty()) return@Canvas
            val barCount = points.size
            val gap = 10.dp.toPx()
            val barWidth = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(10f)

            // Subtle dashed goal reference line
            val targetRatio = (dailyTargetMinutes.toFloat() / maxMinutes.toFloat()).coerceIn(0f, 1f)
            val targetY = size.height * (1f - targetRatio)
            drawLine(
                color = accentColor.copy(alpha = 0.65f),
                start = Offset(0f, targetY),
                end = Offset(size.width, targetY),
                strokeWidth = 1.25.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            )

            points.forEachIndexed { i, point ->
                val x = i * (barWidth + gap)
                drawRoundRect(
                    color = trackColor.copy(alpha = 0.45f),
                    topLeft = Offset(x, 0f),
                    size = Size(barWidth, size.height),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )
                if (point.minutes > 0) {
                    val ratio = (point.minutes.toFloat() / maxMinutes.toFloat()).coerceIn(0.08f, 1f)
                    val h = size.height * ratio * animFactor
                    drawRoundRect(
                        color = if (i == points.lastIndex) accentColor else barColor,
                        topLeft = Offset(x, size.height - h),
                        size = Size(barWidth, h),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            points.forEach { p ->
                Text(
                    text = "${p.labelTr}\n${p.minutes}d",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun PracticeCategoryBreakdownCard(
    sessions: List<PracticeSession>
) {
    val extended = MurshidThemeTokens.extended
    val totalsByType = remember(sessions) {
        PracticeType.entries.map { type ->
            type to sessions.filter { it.type == type }.sumOf { it.durationMinutes }
        }
    }
    val totalMinutes = totalsByType.sumOf { it.second }
    val colors = mapOf(
        PracticeType.READING to MaterialTheme.colorScheme.primary,
        PracticeType.MEMORIZATION to extended.statusActiveText,
        PracticeType.TAJWEED to extended.goldAccent,
        PracticeType.LIVE_MONITOR to extended.statusInfraText
    )
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Çalışma Türü Dağılımı",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (totalMinutes == 0) {
                Text(
                    text = "Kayıtlı oturumların türlere göre dağılımı (Tilavet, Ezber, Tecvid, Canlı Hoca) burada gösterilir.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Box(
                        modifier = Modifier.size(96.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.size(96.dp)) {
                            val strokeW = 12.dp.toPx()
                            drawArc(
                                color = trackColor,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = strokeW)
                            )
                            var startAngle = -90f
                            totalsByType.forEach { (type, mins) ->
                                if (mins > 0) {
                                    val sweep = (mins.toFloat() / totalMinutes.toFloat()) * 360f
                                    drawArc(
                                        color = colors[type] ?: trackColor,
                                        startAngle = startAngle,
                                        sweepAngle = sweep,
                                        useCenter = false,
                                        style = Stroke(width = strokeW, cap = StrokeCap.Butt)
                                    )
                                    startAngle += sweep
                                }
                            }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "$totalMinutes",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "dk",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        totalsByType.forEach { (type, mins) ->
                            val pct = if (totalMinutes > 0) ((mins * 100f) / totalMinutes).toInt() else 0
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .background(color = colors[type] ?: trackColor, shape = CircleShape)
                                    )
                                    Text(
                                        text = type.labelTr,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "$mins dk (%$pct)",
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
}

@Composable
private fun SessionHistoryCard(session: PracticeSession) {
    val dateFormat = remember { SimpleDateFormat("d MMM, HH:mm", Locale.forLanguageTag("tr-TR")) }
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
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
            Text(
                text = "${session.durationMinutes} dk",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}
