package com.example.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.di.AppContainer
import com.example.domain.model.ThemeMode
import com.example.ui.navigation.MurshidRoutes
import com.example.ui.navigation.MurshidTopLevelDestinations
import com.example.ui.navigation.ProgressDestination
import com.example.ui.screens.home.HomeScreen
import com.example.ui.screens.home.HomeViewModel
import com.example.ui.screens.memorization.MemorizationScreen
import com.example.ui.screens.memorization.MemorizationViewModel
import com.example.ui.screens.onboarding.OnboardingScreen
import com.example.ui.screens.progress.ProgressDashboardScreen
import com.example.ui.screens.progress.ProgressViewModel
import com.example.ui.screens.quran.QuranLibraryScreen
import com.example.ui.screens.quran.QuranViewModel
import com.example.ui.screens.quran.SurahReaderScreen
import com.example.ui.screens.settings.MurshidSettingsSheet
import com.example.ui.screens.settings.SettingsViewModel
import com.example.ui.screens.tajweed.TajweedAcademyScreen
import com.example.ui.screens.tajweed.TajweedDetailScreen
import com.example.ui.screens.tajweed.TajweedViewModel
import com.example.ui.screens.teacher.LiveTeacherScreen
import com.example.ui.screens.teacher.LiveTeacherViewModel
import com.example.ui.theme.MurshidTheme

@Composable
fun MurshidApp(container: AppContainer) {
    val factory = remember(container) { MurshidViewModelFactory(container) }
    val settingsViewModel: SettingsViewModel = viewModel(factory = factory)
    val loadedPrefs by settingsViewModel.loadedPreferences.collectAsStateWithLifecycle()
    val preferences = loadedPrefs ?: com.example.domain.model.AppPreferences()

    val darkTheme = when (preferences.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    var showSettingsSheet by remember { mutableStateOf(false) }
    var pendingNavigateToQuran by remember { mutableStateOf(false) }

    MurshidTheme(darkTheme = darkTheme) {
        val currentLoadedPrefs = loadedPrefs
        if (currentLoadedPrefs == null) {
            Box(modifier = Modifier.fillMaxSize())
            return@MurshidTheme
        }

        val navController = rememberNavController()
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentDestination = navBackStackEntry?.destination
        val currentRoute = currentDestination?.route

        val homeViewModel: HomeViewModel = viewModel(factory = factory)
        val quranViewModel: QuranViewModel = viewModel(factory = factory)
        val teacherViewModel: LiveTeacherViewModel = viewModel(factory = factory)
        val tajweedViewModel: TajweedViewModel = viewModel(factory = factory)
        val memorizationViewModel: MemorizationViewModel = viewModel(factory = factory)
        val progressViewModel: ProgressViewModel = viewModel(factory = factory)

        if (!currentLoadedPrefs.hasCompletedOnboarding) {
            OnboardingScreen(
                initialUserName = currentLoadedPrefs.userName,
                onComplete = { enteredName, openDownloader ->
                    if (openDownloader) {
                        quranViewModel.startBulkDownload()
                        pendingNavigateToQuran = true
                    }
                    settingsViewModel.completeOnboarding(enteredName)
                }
            )
            return@MurshidTheme
        }

        androidx.compose.runtime.LaunchedEffect(pendingNavigateToQuran) {
            if (pendingNavigateToQuran) {
                pendingNavigateToQuran = false
                navController.navigate(MurshidRoutes.QURAN) {
                    launchSingleTop = true
                }
            }
        }

        val navigateTopLevel: (String) -> Unit = { route ->
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }

        val showChrome = currentRoute in setOf(
            MurshidRoutes.HOME,
            MurshidRoutes.QURAN,
            MurshidRoutes.TEACHER,
            MurshidRoutes.TAJWEED,
            MurshidRoutes.MEMORIZE,
            MurshidRoutes.PROGRESS
        )

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 600.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    if (showChrome && !useNavigationRail) {
                        Column {
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                            )
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                tonalElevation = 0.dp,
                                windowInsets = WindowInsets.navigationBars
                            ) {
                                MurshidTopLevelDestinations.forEach { dest ->
                                    val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateTopLevel(dest.route) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = dest.labelTr
                                            )
                                        },
                                        label = { Text(dest.labelTr, maxLines = 1) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.primary,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                        ),
                                        modifier = Modifier.testTag("nav_${dest.route}")
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (showChrome && useNavigationRail) {
                        val railDestinations = MurshidTopLevelDestinations + ProgressDestination
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                        ) {
                            railDestinations.forEach { dest ->
                                val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(dest.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.labelTr
                                        )
                                    },
                                    label = { Text(dest.labelTr, maxLines = 1) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                    ),
                                    modifier = Modifier.testTag("rail_${dest.route}")
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        NavHost(
                            navController = navController,
                            startDestination = MurshidRoutes.HOME,
                            enterTransition = { fadeIn(animationSpec = tween(220)) },
                            exitTransition = { fadeOut(animationSpec = tween(180)) },
                            popEnterTransition = { fadeIn(animationSpec = tween(220)) },
                            popExitTransition = { fadeOut(animationSpec = tween(180)) }
                        ) {
                            composable(MurshidRoutes.HOME) {
                                HomeScreen(
                                    viewModel = homeViewModel,
                                    userName = preferences.userName,
                                    onNavigate = { route ->
                                        if (route == MurshidRoutes.PROGRESS) {
                                            navController.navigate(MurshidRoutes.PROGRESS) {
                                                launchSingleTop = true
                                            }
                                        } else {
                                            navigateTopLevel(route)
                                        }
                                    },
                                    onContinueReading = { surahNo, ayahNo ->
                                        navController.navigate(MurshidRoutes.surahReader(surahNo, ayahNo))
                                    },
                                    onOpenSettings = { showSettingsSheet = true }
                                )
                            }

                            composable(MurshidRoutes.QURAN) {
                                QuranLibraryScreen(
                                    viewModel = quranViewModel,
                                    onSurahSelected = { surahNo, ayahNo ->
                                        navController.navigate(MurshidRoutes.surahReader(surahNo, ayahNo))
                                    },
                                    onOpenSettings = { showSettingsSheet = true }
                                )
                            }

                            composable(
                                route = MurshidRoutes.SURAH_READER,
                                arguments = listOf(
                                    navArgument("surahNumber") { type = NavType.IntType },
                                    navArgument("ayahNumber") {
                                        type = NavType.IntType
                                        defaultValue = 1
                                    }
                                )
                            ) { entry ->
                                val surahNo = entry.arguments?.getInt("surahNumber") ?: 1
                                val ayahNo = entry.arguments?.getInt("ayahNumber") ?: 1
                                SurahReaderScreen(
                                    surahNumber = surahNo,
                                    initialAyahNumber = ayahNo,
                                    viewModel = quranViewModel,
                                    onBack = { navController.popBackStack() },
                                    onOpenSettings = { showSettingsSheet = true }
                                )
                            }

                            composable(MurshidRoutes.TEACHER) {
                                LiveTeacherScreen(
                                    viewModel = teacherViewModel,
                                    onOpenTajweed = { navigateTopLevel(MurshidRoutes.TAJWEED) }
                                )
                            }

                            composable(MurshidRoutes.TAJWEED) {
                                TajweedAcademyScreen(
                                    viewModel = tajweedViewModel,
                                    onTopicSelected = { topicId ->
                                        navController.navigate(MurshidRoutes.tajweedDetail(topicId))
                                    }
                                )
                            }

                            composable(
                                route = MurshidRoutes.TAJWEED_DETAIL,
                                arguments = listOf(navArgument("topicId") { type = NavType.StringType })
                            ) { entry ->
                                val topicId = entry.arguments?.getString("topicId").orEmpty()
                                TajweedDetailScreen(
                                    topicId = topicId,
                                    viewModel = tajweedViewModel,
                                    onBack = { navController.popBackStack() },
                                    onPracticeWithTeacher = { navigateTopLevel(MurshidRoutes.TEACHER) }
                                )
                            }

                            composable(MurshidRoutes.MEMORIZE) {
                                MemorizationScreen(
                                    viewModel = memorizationViewModel,
                                    onOpenVoiceTeacher = {
                                        navigateTopLevel(MurshidRoutes.TEACHER)
                                    }
                                )
                            }

                            composable(MurshidRoutes.PROGRESS) {
                                ProgressDashboardScreen(
                                    viewModel = progressViewModel,
                                    onNavigate = { route -> navigateTopLevel(route) },
                                    onBack = if (!useNavigationRail) ({ navController.popBackStack() }) else null
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showSettingsSheet) {
            val whisperModelState by teacherViewModel.whisperModelState.collectAsStateWithLifecycle()
            MurshidSettingsSheet(
                preferences = preferences,
                onDismiss = { showSettingsSheet = false },
                onThemeModeChange = settingsViewModel::setThemeMode,
                onShowTranslationChange = settingsViewModel::setShowTranslation,
                onArabicFontSizeChange = settingsViewModel::setArabicFontSize,
                onUserNameSave = settingsViewModel::setUserName,
                onReciterChange = settingsViewModel::setSelectedReciterId,
                whisperModelState = whisperModelState,
                onDownloadWhisperModel = teacherViewModel::downloadWhisperModel,
                onCancelWhisperModel = teacherViewModel::cancelWhisperModelDownload,
                onDeleteWhisperModel = teacherViewModel::deleteWhisperModel
            )
        }
    }
}
