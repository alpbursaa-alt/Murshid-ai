package com.example.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.ui.graphics.vector.ImageVector

object MurshidRoutes {
    const val HOME = "home"
    const val TEACHER = "teacher"
    const val TAJWEED = "tajweed"
    const val TAJWEED_DETAIL = "tajweed/{topicId}"
    const val MEMORIZE = "memorize"
    const val QURAN = "quran"
    const val SURAH_READER = "quran/{surahNumber}?ayah={ayahNumber}"
    const val PROGRESS = "progress"

    fun tajweedDetail(topicId: String) = "tajweed/$topicId"
    fun surahReader(surahNumber: Int, ayahNumber: Int = 1) = "quran/$surahNumber?ayah=$ayahNumber"
}

data class TopLevelDestination(
    val route: String,
    val labelTr: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

val MurshidTopLevelDestinations = listOf(
    TopLevelDestination(
        route = MurshidRoutes.HOME,
        labelTr = "Ana Sayfa",
        selectedIcon = Icons.Filled.Home,
        unselectedIcon = Icons.Outlined.Home
    ),
    TopLevelDestination(
        route = MurshidRoutes.QURAN,
        labelTr = "Kur'an",
        selectedIcon = Icons.AutoMirrored.Filled.MenuBook,
        unselectedIcon = Icons.AutoMirrored.Outlined.MenuBook
    ),
    TopLevelDestination(
        route = MurshidRoutes.TEACHER,
        labelTr = "Hoca",
        selectedIcon = Icons.Filled.Mic,
        unselectedIcon = Icons.Outlined.Mic
    ),
    TopLevelDestination(
        route = MurshidRoutes.TAJWEED,
        labelTr = "Tecvid",
        selectedIcon = Icons.Filled.AutoAwesome,
        unselectedIcon = Icons.Outlined.AutoAwesome
    ),
    TopLevelDestination(
        route = MurshidRoutes.MEMORIZE,
        labelTr = "Ezber",
        selectedIcon = Icons.Filled.Psychology,
        unselectedIcon = Icons.Outlined.Psychology
    )
)

// Progress is directly accessible from Home quick modules & header icon, or side rail on wide screens!
val ProgressDestination = TopLevelDestination(
    route = MurshidRoutes.PROGRESS,
    labelTr = "Gelişim",
    selectedIcon = Icons.Filled.BarChart,
    unselectedIcon = Icons.Outlined.BarChart
)
