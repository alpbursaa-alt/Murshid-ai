package com.example.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AppPreferences
import com.example.domain.model.QuranReciters
import com.example.domain.model.ThemeMode
import com.example.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.murshidDataStore: DataStore<Preferences> by preferencesDataStore(name = "murshid_settings")

class SettingsRepositoryImpl(private val context: Context) : SettingsRepository {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SHOW_TRANSLATION = booleanPreferencesKey("show_turkish_translation")
        val ARABIC_FONT_SIZE = floatPreferencesKey("arabic_font_size_sp")
        val LAST_SURAH = intPreferencesKey("last_read_surah")
        val LAST_AYAH = intPreferencesKey("last_read_ayah")
        val LAST_SURAH_NAME = stringPreferencesKey("last_read_surah_name")
        val USER_NAME = stringPreferencesKey("user_name")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val SELECTED_RECITER_ID = stringPreferencesKey("selected_reciter_id")
        val AUTO_PLAY_NEXT_AYAH = booleanPreferencesKey("auto_play_next_ayah")
        val AUTO_ADVANCE_NEXT_SURAH = booleanPreferencesKey("auto_advance_next_surah")
        val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
    }

    override val preferences: Flow<AppPreferences> = context.murshidDataStore.data.map { prefs ->
        AppPreferences(
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name)
            }.getOrDefault(ThemeMode.SYSTEM),
            showTurkishTranslation = prefs[Keys.SHOW_TRANSLATION] ?: true,
            arabicFontSizeSp = prefs[Keys.ARABIC_FONT_SIZE] ?: 28f,
            lastReadSurahNumber = prefs[Keys.LAST_SURAH] ?: 1,
            lastReadAyahNumber = prefs[Keys.LAST_AYAH] ?: 1,
            lastReadSurahNameTr = prefs[Keys.LAST_SURAH_NAME] ?: "Fâtiha",
            userName = prefs[Keys.USER_NAME].orEmpty(),
            hasCompletedOnboarding = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            selectedReciterId = QuranReciters.byId(prefs[Keys.SELECTED_RECITER_ID]).id,
            autoPlayNextAyah = prefs[Keys.AUTO_PLAY_NEXT_AYAH] ?: true,
            autoAdvanceNextSurah = prefs[Keys.AUTO_ADVANCE_NEXT_SURAH] ?: false,
            playbackSpeed = (prefs[Keys.PLAYBACK_SPEED] ?: 1.0f).coerceIn(0.75f, 1.5f)
        )
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        context.murshidDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    override suspend fun setShowTurkishTranslation(show: Boolean) {
        context.murshidDataStore.edit { it[Keys.SHOW_TRANSLATION] = show }
    }

    override suspend fun setArabicFontSizeSp(sizeSp: Float) {
        context.murshidDataStore.edit { it[Keys.ARABIC_FONT_SIZE] = sizeSp.coerceIn(20f, 44f) }
    }

    override suspend fun updateLastRead(
        surahNumber: Int,
        ayahNumber: Int,
        surahNameTurkish: String
    ) {
        context.murshidDataStore.edit {
            it[Keys.LAST_SURAH] = surahNumber
            it[Keys.LAST_AYAH] = ayahNumber
            it[Keys.LAST_SURAH_NAME] = surahNameTurkish
        }
    }

    override suspend fun setUserName(name: String) {
        context.murshidDataStore.edit {
            it[Keys.USER_NAME] = name.trim().take(40)
        }
    }

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        context.murshidDataStore.edit {
            it[Keys.ONBOARDING_COMPLETED] = completed
        }
    }

    override suspend fun setSelectedReciterId(reciterId: String) {
        val validId = QuranReciters.byId(reciterId).id
        context.murshidDataStore.edit {
            it[Keys.SELECTED_RECITER_ID] = validId
        }
    }

    override suspend fun setAutoPlayNextAyah(enabled: Boolean) {
        context.murshidDataStore.edit { it[Keys.AUTO_PLAY_NEXT_AYAH] = enabled }
    }

    override suspend fun setAutoAdvanceNextSurah(enabled: Boolean) {
        context.murshidDataStore.edit { it[Keys.AUTO_ADVANCE_NEXT_SURAH] = enabled }
    }

    override suspend fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.75f, 1.5f)
        context.murshidDataStore.edit { it[Keys.PLAYBACK_SPEED] = clamped }
    }
}
