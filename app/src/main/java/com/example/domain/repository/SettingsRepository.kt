package com.example.domain.repository

import com.example.domain.model.AppPreferences
import com.example.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val preferences: Flow<AppPreferences>
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setShowTurkishTranslation(show: Boolean)
    suspend fun setArabicFontSizeSp(sizeSp: Float)
    suspend fun updateLastRead(surahNumber: Int, ayahNumber: Int, surahNameTurkish: String)
    suspend fun setUserName(name: String)
    suspend fun setOnboardingCompleted(completed: Boolean)
    suspend fun setSelectedReciterId(reciterId: String)
    suspend fun setAutoPlayNextAyah(enabled: Boolean)
    suspend fun setAutoAdvanceNextSurah(enabled: Boolean)
    suspend fun setPlaybackSpeed(speed: Float)
}
