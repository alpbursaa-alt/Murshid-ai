package com.example.ui.screens.memorization

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.HifzSubScreen

@Composable
fun MemorizationScreen(
    viewModel: MemorizationViewModel,
    onOpenVoiceTeacher: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val surahs by viewModel.surahs.collectAsStateWithLifecycle()
    val allEntries by viewModel.allEntries.collectAsStateWithLifecycle()
    val dueReviews by viewModel.dueReviews.collectAsStateWithLifecycle()
    val weakEntries by viewModel.weakEntries.collectAsStateWithLifecycle()
    val plans by viewModel.plans.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val calendarDays by viewModel.calendarDays.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showSurahPicker by remember { mutableStateOf(false) }

    BackHandler(enabled = state.activeSubScreen != HifzSubScreen.DASHBOARD) {
        viewModel.navigateBackToDashboard()
    }

    LaunchedEffect(state.feedbackMessageTr) {
        state.feedbackMessageTr?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    LaunchedEffect(state.errorTr) {
        state.errorTr?.let {
            snackbarHostState.showSnackbar(it)
        }
    }

    val currentEntry = remember(allEntries, state.selectedSurahNumber, state.currentAyah?.numberInSurah) {
        allEntries.firstOrNull {
            it.surahNumber == state.selectedSurahNumber && it.ayahNumber == state.currentAyah?.numberInSurah
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
        ) {
            // Consistent Top Header for Hifz Coach Dashboard & Sub-Screens
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (state.activeSubScreen != HifzSubScreen.DASHBOARD) {
                    IconButton(
                        onClick = viewModel::navigateBackToDashboard,
                        modifier = Modifier.testTag("hifz_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Hıfz Koçuna dön"
                        )
                    }
                }
                Column(modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text(
                        text = state.activeSubScreen.titleTr,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (state.activeSubScreen == HifzSubScreen.DASHBOARD) {
                        Text(
                            text = "Aralıklı tekrar, aktif hatırlama ve sesli kontrol",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (state.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                when (state.activeSubScreen) {
                    HifzSubScreen.DASHBOARD -> HifzDashboardView(
                        state = state,
                        allEntries = allEntries,
                        dueReviews = dueReviews,
                        weakEntries = weakEntries,
                        plans = plans,
                        onNavigate = viewModel::navigateTo,
                        onOpenVoiceTeacher = onOpenVoiceTeacher,
                        onStartPlan = viewModel::startPlanSession,
                        onTogglePlan = viewModel::togglePlanActive,
                        onDeletePlan = viewModel::deletePlan,
                        onSeedSampleData = viewModel::seedSampleTestData,
                        modifier = Modifier.weight(1f)
                    )

                    HifzSubScreen.DAILY_REVISIONS -> DailyRevisionListView(
                        dueReviews = dueReviews,
                        weakEntries = weakEntries,
                        weakOnlyFilter = state.weakOnlyFilter,
                        onToggleWeakFilter = viewModel::toggleWeakOnlyFilter,
                        onReviewEntry = { entry ->
                            viewModel.loadSurahRangeOfflineFirst(
                                surahNumber = entry.surahNumber,
                                surahNameTr = entry.surahNameTurkish,
                                startAyah = 1,
                                endAyah = maxOf(7, entry.ayahNumber),
                                targetSubScreen = HifzSubScreen.HIDDEN_TEST,
                                initialAyahNumber = entry.ayahNumber
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )

                    HifzSubScreen.NEW_SESSION -> NewSessionSetupView(
                        state = state,
                        onOpenSurahPicker = { showSurahPicker = true },
                        onUpdateRange = viewModel::updateAyahRange,
                        onSelectLearningMode = viewModel::setLearningMode,
                        onStartSession = { viewModel.navigateTo(HifzSubScreen.HIDDEN_TEST) },
                        onSavePlan = { title, dailyNew, dailyRev ->
                            viewModel.createPlan(
                                titleTr = title,
                                surahNumber = state.selectedSurahNumber,
                                surahNameTr = state.selectedSurahNameTr,
                                startAyah = state.startAyah,
                                endAyah = state.endAyah,
                                dailyNewAyahs = dailyNew,
                                dailyRevisionTarget = dailyRev,
                                preferredMode = state.learningMode
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )

                    HifzSubScreen.HIDDEN_TEST -> HiddenVerseTestView(
                        state = state,
                        currentEntry = currentEntry,
                        playbackState = playbackState,
                        onSelectLearningMode = viewModel::setLearningMode,
                        onAdvanceHint = viewModel::advanceHintStage,
                        onToggleReveal = viewModel::toggleFullVerseReveal,
                        onToggleWordMask = viewModel::toggleWordMaskMode,
                        onToggleSingleWord = viewModel::toggleSingleWordHidden,
                        onRevealAllWords = viewModel::revealAllHiddenWords,
                        onToggleTranslationHint = viewModel::toggleTranslationHint,
                        onIncrementRepetition = viewModel::incrementRepetition,
                        onPlayAudio = { viewModel.playReferenceAudio() },
                        onPrevAyah = viewModel::previousAyah,
                        onNextAyah = viewModel::nextAyah,
                        onSelectMistakeType = viewModel::setSelectedMistakeType,
                        onGrade = { grade -> viewModel.submitRecallGrade(grade) },
                        onOpenVoiceTeacher = onOpenVoiceTeacher,
                        onSaveSummary = { viewModel.saveSessionSummaryToHistory("Gizli Ayet Testi") },
                        modifier = Modifier.weight(1f)
                    )

                    HifzSubScreen.WORD_COMPLETION -> WordCompletionExerciseView(
                        state = state,
                        onSelectOption = viewModel::selectWordCompletionOption,
                        onNextQuestion = viewModel::nextWordQuestionAyah,
                        onSaveSummary = { viewModel.saveSessionSummaryToHistory("Kelime Tamamlama") },
                        modifier = Modifier.weight(1f)
                    )

                    HifzSubScreen.RANDOM_AYAH_TEST -> RandomAyahTestView(
                        state = state,
                        onSetTransitionMode = viewModel::setTransitionTestMode,
                        onRevealAnswer = viewModel::revealRandomAnswer,
                        onGrade = viewModel::gradeRandomQuestion,
                        onSkipNext = { viewModel.generateNextRandomQuestion(state.isTransitionTestMode) },
                        modifier = Modifier.weight(1f)
                    )

                    HifzSubScreen.HISTORY -> MemorizationHistoryView(
                        history = history,
                        onSeedSampleData = viewModel::seedSampleTestData,
                        modifier = Modifier.weight(1f)
                    )

                    HifzSubScreen.CALENDAR -> RevisionCalendarView(
                        days = calendarDays,
                        selectedDayOffset = state.selectedCalendarDayOffset,
                        allEntries = allEntries,
                        history = history,
                        onSelectDay = viewModel::selectCalendarDay,
                        onReviewEntry = { entry ->
                            viewModel.loadSurahRangeOfflineFirst(
                                surahNumber = entry.surahNumber,
                                surahNameTr = entry.surahNameTurkish,
                                startAyah = 1,
                                endAyah = maxOf(7, entry.ayahNumber),
                                targetSubScreen = HifzSubScreen.HIDDEN_TEST,
                                initialAyahNumber = entry.ayahNumber
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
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

    if (showSurahPicker) {
        AlertDialog(
            onDismissRequest = { showSurahPicker = false },
            title = { Text("Çalışılacak Sureyi Seç") },
            text = {
                if (surahs.isEmpty()) {
                    Text("Yerel veritabanında yalnızca Fâtiha Suresi mevcut. Diğer sureler Kur'an Kütüphanesinden içe aktarılabilir.")
                } else {
                    LazyColumn(modifier = Modifier.height(320.dp)) {
                        items(surahs, key = { it.number }) { s ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.loadSurahRangeOfflineFirst(
                                            surahNumber = s.number,
                                            surahNameTr = s.nameTurkish,
                                            startAyah = 1,
                                            endAyah = s.ayahCount
                                        )
                                        showSurahPicker = false
                                    }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "${s.number}.",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "${s.nameTurkish} (${s.ayahCount} ayet)",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSurahPicker = false }) {
                    Text("Kapat")
                }
            }
        )
    }
}
