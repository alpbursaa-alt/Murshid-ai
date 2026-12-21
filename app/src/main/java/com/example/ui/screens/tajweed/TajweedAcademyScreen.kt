package com.example.ui.screens.tajweed

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.FeatureStatus
import com.example.domain.model.TajweedCategory
import com.example.domain.model.TajweedLevel
import com.example.domain.model.TajweedTopic
import com.example.ui.components.FeatureStatusBadge
import com.example.ui.components.ManuscriptDivider
import com.example.ui.theme.EmeraldForest
import com.example.ui.theme.GoldAntique
import com.example.ui.theme.IvoryCard
import com.example.ui.theme.MurshidThemeTokens
import com.example.ui.theme.arabicTermTextStyle

@Composable
fun TajweedAcademyScreen(
    viewModel: TajweedViewModel,
    onTopicSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val totalCount = state.allTopics.size.coerceAtLeast(1)
    val rawProgress = (state.completedCount.toFloat() / totalCount).coerceIn(0f, 1f)
    val progress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "tajweed_banner_progress"
    )
    var showMakharijExplorer by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Tecvid Akademisi",
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        FeatureStatusBadge(status = FeatureStatus.IMPLEMENTED)
                    }
                    Text(
                        text = "Klasik kıraat kaynaklarına dayalı 13 temel tecvid modülü (Başlangıç → İleri)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Editorial Banner Header
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = EmeraldForest
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(142.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_tajweed_banner_1797871065892),
                            contentDescription = stringResource(R.string.cd_tajweed_banner),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            EmeraldForest.copy(alpha = 0.72f),
                                            EmeraldForest.copy(alpha = 0.90f)
                                        )
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 22.dp, vertical = 18.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                            horizontalAlignment = Alignment.End
                        ) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "عِلْمُ التَّجْوِيدِ",
                                    style = arabicTermTextStyle(22f),
                                    color = GoldAntique
                                )
                                Text(
                                    text = "Tamamlanan: ${state.completedCount} / ${state.allTopics.size} ders",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = IvoryCard
                                )
                            }
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth(0.75f)
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = GoldAntique,
                                trackColor = IvoryCard.copy(alpha = 0.25f),
                                strokeCap = StrokeCap.Round
                            )
                        }
                    }
                }
            }

            // Collapsible Interactive Makharij & 28-Letter Explorer Entry Card
            item {
                val extended = MurshidThemeTokens.extended
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { showMakharijExplorer = !showMakharijExplorer }
                        .testTag("toggle_makharij_explorer"),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(0.75.dp, extended.goldAccent.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.RecordVoiceOver,
                                contentDescription = null,
                                tint = extended.goldAccent,
                                modifier = Modifier.size(22.dp)
                            )
                            Column {
                                Text(
                                    text = "Harf ve Mahreç Gezgini (28 Harf)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Şematik diyagram üzerinde 5 mahreç bölgesini keşfet",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Icon(
                            imageVector = if (showMakharijExplorer) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = if (showMakharijExplorer) "Gezgini gizle" else "Gezgini aç",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                AnimatedVisibility(
                    visible = showMakharijExplorer,
                    enter = fadeIn(tween(220)) + expandVertically(tween(260)),
                    exit = fadeOut(tween(160)) + shrinkVertically(tween(220))
                ) {
                    InteractiveMakharijExplorerCard(
                        selectedZone = state.selectedZone,
                        selectedLetter = state.selectedLetter,
                        onSelectZone = viewModel::selectZone,
                        onSelectLetter = viewModel::selectLetter
                    )
                }
            }

            // Level Progression Filter Chips
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Seviye",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = state.selectedLevel == null,
                            onClick = { viewModel.selectLevel(null) },
                            label = { Text("Tüm Seviyeler") },
                            modifier = Modifier.testTag("tajweed_level_all")
                        )
                        TajweedLevel.entries.forEach { level ->
                            FilterChip(
                                selected = state.selectedLevel == level,
                                onClick = { viewModel.selectLevel(level) },
                                label = { Text(level.titleTr) },
                                modifier = Modifier.testTag("tajweed_level_${level.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            // Category Filter Chips
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Konu Grubu",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TajweedCategory.entries.forEach { category ->
                            FilterChip(
                                selected = state.selectedCategory == category,
                                onClick = { viewModel.selectCategory(category) },
                                label = { Text(category.titleTr) },
                                modifier = Modifier.testTag("tajweed_filter_${category.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            if (state.filteredTopics.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Text(
                            text = "Bu seviye ve konu filtresiyle eşleşen ders bulunamadı.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                val groupedByLevel = state.filteredTopics
                    .groupBy { it.level }
                    .toSortedMap(compareBy { it.order })

                groupedByLevel.forEach { (level, levelTopics) ->
                    val completedInLevel = levelTopics.count { it.isCompleted }
                    item(key = "section_${level.name}") {
                        Column(
                            modifier = Modifier.padding(top = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = when (level) {
                                        TajweedLevel.BEGINNER -> "Başlangıç • Temel Harf ve Kurallar"
                                        TajweedLevel.INTERMEDIATE -> "Orta • İdğâm, Med ve Gunne"
                                        TajweedLevel.ADVANCED -> "İleri • Vakıf ve Kıraat İncelikleri"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "$completedInLevel / ${levelTopics.size}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MurshidThemeTokens.extended.goldAccent
                                )
                            }
                            ManuscriptDivider()
                        }
                    }

                    items(levelTopics, key = { it.id }) { topic ->
                        TajweedTopicCard(
                            topic = topic,
                            onClick = { onTopicSelected(topic.id) }
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(14.dp)) }
        }
    }
}

@Composable
private fun TajweedTopicCard(
    topic: TajweedTopic,
    onClick: () -> Unit
) {
    val extended = MurshidThemeTokens.extended
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("tajweed_topic_${topic.id}"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(
            0.75.dp,
            if (topic.isCompleted) extended.statusActiveText.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${topic.orderIndex}. ${topic.category.titleTr}",
                        style = MaterialTheme.typography.labelMedium,
                        color = extended.goldAccent
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Text(
                            text = topic.level.titleTr,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                Icon(
                    imageVector = if (topic.isCompleted) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                    contentDescription = if (topic.isCompleted) "Tamamlandı" else "Tamamlanmadı",
                    tint = if (topic.isCompleted) extended.statusActiveText else MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(20.dp)
                )
            }

            Text(
                text = topic.titleTr,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Text(
                    text = topic.subtitleArabic,
                    style = arabicTermTextStyle(20f),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Text(
                text = topic.shortDescriptionTr,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (topic.quizTotalQuestions > 0 || topic.repetitionsCompleted > 0 || topic.referenceAudioUrl != null) {
                Row(
                    modifier = Modifier.padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (topic.quizTotalQuestions > 0) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = extended.statusActiveBg.copy(alpha = 0.55f)
                        ) {
                            Text(
                                text = "Test: ${topic.quizBestScore}/${topic.quizTotalQuestions}",
                                style = MaterialTheme.typography.labelSmall,
                                color = extended.statusActiveText,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    if (topic.repetitionsCompleted > 0) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Text(
                                text = "${topic.repetitionsCompleted} tekrar",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    if (topic.referenceAudioUrl != null) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                        ) {
                            Text(
                                text = "Kâri kaydı mevcut",
                                style = MaterialTheme.typography.labelSmall,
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
