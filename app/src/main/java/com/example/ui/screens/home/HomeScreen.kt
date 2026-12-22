package com.example.ui.screens.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.FeatureStatus
import com.example.ui.components.FeatureStatusBadge
import com.example.ui.components.ManuscriptDivider
import com.example.ui.navigation.MurshidRoutes
import com.example.ui.theme.EmeraldForest
import com.example.ui.theme.GoldAntique
import com.example.ui.theme.IvoryCard
import com.example.ui.theme.MurshidThemeTokens

private data class QuickModuleItem(
    val route: String,
    val titleTr: String,
    val subtitleTr: String,
    val icon: ImageVector,
    val status: FeatureStatus
)

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    userName: String = "",
    onNavigate: (String) -> Unit,
    onContinueReading: (Int, Int) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showGoalDialog by remember { mutableStateOf(false) }
    val greeting = remember { personalizedTurkishGreeting() }
    val trLocale = remember { java.util.Locale.forLanguageTag("tr-TR") }

    val modules = remember {
        listOf(
            QuickModuleItem(
                route = MurshidRoutes.QURAN,
                titleTr = "Kur'an Kütüphanesi",
                subtitleTr = "114 sure, çoklu kâri seçimi, Osmânî hat ve ayet bazlı TDV meâli",
                icon = Icons.AutoMirrored.Outlined.MenuBook,
                status = FeatureStatus.IMPLEMENTED
            ),
            QuickModuleItem(
                route = MurshidRoutes.TEACHER,
                titleTr = "Canlı Kur'an Hocası",
                subtitleTr = "Çevrimdışı, gerçek zamanlı kelime takibi ve anlık hata düzeltme",
                icon = Icons.Outlined.Mic,
                status = FeatureStatus.IMPLEMENTED
            ),
            QuickModuleItem(
                route = MurshidRoutes.TAJWEED,
                titleTr = "Tecvid Akademisi",
                subtitleTr = "Başlangıçtan ileriye 13 modül, mahreç gezgini ve kısa testler",
                icon = Icons.Outlined.AutoAwesome,
                status = FeatureStatus.IMPLEMENTED
            ),
            QuickModuleItem(
                route = MurshidRoutes.MEMORIZE,
                titleTr = "Hıfz Koçu & Ezber",
                subtitleTr = "Aralıklı tekrar, gizli ayet testi, kelime tamamlama ve takvim",
                icon = Icons.Outlined.Psychology,
                status = FeatureStatus.IMPLEMENTED
            ),
            QuickModuleItem(
                route = MurshidRoutes.PROGRESS,
                titleTr = "Gelişim Paneli",
                subtitleTr = "Haftalık grafik, kategori dağılımı ve çalışma geçmişi",
                icon = Icons.Outlined.BarChart,
                status = FeatureStatus.IMPLEMENTED
            )
        )
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Brand Bar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Murshid AI",
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Tilavet, Tecvid ve Hafızlık Rehberi",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { onNavigate(MurshidRoutes.PROGRESS) },
                            modifier = Modifier.testTag("home_progress_icon_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.BarChart,
                                contentDescription = stringResource(R.string.nav_progress),
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("home_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = stringResource(R.string.cd_theme_toggle),
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }
            }

            // Serene Emerald Hero Card with Personalized Greeting & Continue Reading CTA
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = EmeraldForest,
                    shadowElevation = 2.dp
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(216.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_hero_emerald_1797871065103),
                            contentDescription = stringResource(R.string.cd_hero_background),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            EmeraldForest.copy(alpha = 0.93f),
                                            EmeraldForest.copy(alpha = 0.72f),
                                            Color.Transparent
                                        )
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(22.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = if (userName.isNotBlank()) {
                                        "SELÂMÜN ALEYKÜM, ${userName.uppercase(trLocale)} • ${greeting.uppercase(trLocale)}"
                                    } else {
                                        "SELÂMÜN ALEYKÜM • ${greeting.uppercase(trLocale)}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = GoldAntique,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Huzurlu bir tilavet\nve tefekkür vakti",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = IvoryCard
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Son okuma: ${state.preferences.lastReadSurahNameTr} Suresi, ${state.preferences.lastReadAyahNumber}. Ayet",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = IvoryCard.copy(alpha = 0.84f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Button(
                                onClick = {
                                    onContinueReading(
                                        state.preferences.lastReadSurahNumber,
                                        state.preferences.lastReadAyahNumber
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = GoldAntique,
                                    contentColor = EmeraldForest
                                ),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.testTag("continue_learning_button")
                            ) {
                                Text(
                                    text = "Kaldığın Yerden Devam Et",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Continue Recitation & Continue Memorization Quick Resume Pair
            item {
                ContinueActionPair(
                    onContinueRecitation = { onNavigate(MurshidRoutes.TEACHER) },
                    onContinueMemorization = { onNavigate(MurshidRoutes.MEMORIZE) },
                    dueReviewCount = state.summary.dueReviewCount
                )
            }

            // Daily Quran Goal + Tajweed Progress + Metrics
            item {
                DailyGoalsCard(
                    todayReadingMinutes = state.summary.todayReadingMinutes,
                    targetReadingMinutes = state.dailyGoal.dailyReadingMinutesTarget,
                    memorizedAyahCount = state.summary.memorizedAyahCount,
                    dailyVersesTarget = state.dailyGoal.dailyVersesMemorizeTarget,
                    dueReviewCount = state.summary.dueReviewCount,
                    completedTajweedCount = state.summary.completedTajweedCount,
                    totalTajweedCount = state.summary.totalTajweedCount,
                    streakDays = state.summary.streakDays,
                    onEditGoals = { showGoalDialog = true }
                )
            }

            // Daily Revision Reminder Banner
            item {
                DailyRevisionReminderCard(
                    dueReviewCount = state.summary.dueReviewCount,
                    onOpenMemorization = { onNavigate(MurshidRoutes.MEMORIZE) }
                )
            }

            // Recent Activity Feed
            item {
                RecentActivitySection(
                    sessions = state.summary.recentSessions,
                    onSeeAll = { onNavigate(MurshidRoutes.PROGRESS) }
                )
            }

            // Section Heading for Quick Modules
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Eğitim Modülleri",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    ManuscriptDivider()
                }
            }

            // Module Cards
            items(modules.size) { index ->
                val item = modules[index]
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { onNavigate(item.route) }
                        .testTag("home_module_${item.route}"),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = item.titleTr,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = item.subtitleTr,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FeatureStatusBadge(status = item.status)
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Concise Editorial Integrity Note
            item {
                val extended = MurshidThemeTokens.extended
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(0.5.dp, extended.goldAccent.copy(alpha = 0.3f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "Doğrulanmış İçerik ve Şeffaflık",
                            style = MaterialTheme.typography.labelLarge,
                            color = extended.goldAccent
                        )
                        Text(
                            text = "Kur'an metinleri yapay zeka tarafından üretilmez; 13 derslik tecvid müfredatı klasik kaynaklara dayanır. Belirsiz ses değerlendirmeleri asla kesin hata olarak sunulmaz.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }

    if (showGoalDialog) {
        EditDailyGoalsDialog(
            initialMinutes = state.dailyGoal.dailyReadingMinutesTarget,
            initialVerses = state.dailyGoal.dailyVersesMemorizeTarget,
            initialTajweed = state.dailyGoal.dailyTajweedLessonsTarget,
            onDismiss = { showGoalDialog = false },
            onSave = { mins, verses, tajweed ->
                viewModel.updateDailyGoal(mins, verses, tajweed)
                showGoalDialog = false
            }
        )
    }
}
