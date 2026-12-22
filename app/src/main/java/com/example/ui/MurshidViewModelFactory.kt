package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.di.AppContainer
import com.example.ui.screens.home.HomeViewModel
import com.example.ui.screens.memorization.MemorizationViewModel
import com.example.ui.screens.progress.ProgressViewModel
import com.example.ui.screens.quran.QuranViewModel
import com.example.ui.screens.settings.SettingsViewModel
import com.example.ui.screens.tajweed.TajweedViewModel
import com.example.ui.screens.teacher.LiveTeacherViewModel

class MurshidViewModelFactory(
    private val container: AppContainer
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(HomeViewModel::class.java) -> HomeViewModel(
                quranRepository = container.quranRepository,
                learningProgressRepository = container.learningProgressRepository,
                settingsRepository = container.settingsRepository
            ) as T

            modelClass.isAssignableFrom(QuranViewModel::class.java) -> QuranViewModel(
                quranRepository = container.quranRepository,
                learningProgressRepository = container.learningProgressRepository,
                settingsRepository = container.settingsRepository,
                audioPlayer = container.referenceAudioPlayer
            ) as T

            modelClass.isAssignableFrom(LiveTeacherViewModel::class.java) -> LiveTeacherViewModel(
                liveRecitationRepository = container.liveRecitationRepository,
                referenceAudioPlayer = container.referenceAudioPlayer
            ) as T

            modelClass.isAssignableFrom(TajweedViewModel::class.java) -> TajweedViewModel(
                tajweedRepository = container.tajweedRepository,
                learningProgressRepository = container.learningProgressRepository,
                referenceAudioPlayer = container.referenceAudioPlayer
            ) as T

            modelClass.isAssignableFrom(MemorizationViewModel::class.java) -> MemorizationViewModel(
                quranRepository = container.quranRepository,
                memorizationRepository = container.memorizationRepository,
                learningProgressRepository = container.learningProgressRepository,
                referenceAudioPlayer = container.referenceAudioPlayer,
                srsEngine = container.spacedRepetitionEngine,
                settingsRepository = container.settingsRepository
            ) as T

            modelClass.isAssignableFrom(ProgressViewModel::class.java) -> ProgressViewModel(
                learningProgressRepository = container.learningProgressRepository
            ) as T

            modelClass.isAssignableFrom(SettingsViewModel::class.java) -> SettingsViewModel(
                settingsRepository = container.settingsRepository
            ) as T

            else -> throw IllegalArgumentException("Bilinmeyen ViewModel sınıfı: ${modelClass.name}")
        }
    }
}
