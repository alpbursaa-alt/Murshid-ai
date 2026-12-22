package com.example.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.model.AppPreferences
import com.example.domain.model.QuranReciters
import com.example.domain.model.ThemeMode
import com.example.domain.repository.SettingsRepository
import com.example.ui.components.ManuscriptDivider
import com.example.ui.components.ReciterPickerBottomSheet
import com.example.ui.theme.arabicTermTextStyle
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val settingsRepository: SettingsRepository
) : ViewModel() {
    val loadedPreferences: StateFlow<AppPreferences?> = settingsRepository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val preferences: StateFlow<AppPreferences> = settingsRepository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferences())

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun setShowTranslation(show: Boolean) {
        viewModelScope.launch { settingsRepository.setShowTurkishTranslation(show) }
    }

    fun setArabicFontSize(sizeSp: Float) {
        viewModelScope.launch { settingsRepository.setArabicFontSizeSp(sizeSp) }
    }

    fun setUserName(name: String) {
        viewModelScope.launch { settingsRepository.setUserName(name) }
    }

    fun completeOnboarding(userName: String) {
        viewModelScope.launch {
            settingsRepository.setUserName(userName)
            settingsRepository.setOnboardingCompleted(true)
        }
    }

    fun setSelectedReciterId(reciterId: String) {
        viewModelScope.launch { settingsRepository.setSelectedReciterId(reciterId) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MurshidSettingsSheet(
    preferences: AppPreferences,
    onDismiss: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onShowTranslationChange: (Boolean) -> Unit,
    onArabicFontSizeChange: (Float) -> Unit,
    onUserNameSave: (String) -> Unit,
    onReciterChange: (String) -> Unit = {},
    whisperModelState: com.example.data.engine.WhisperModelState? = null,
    onDownloadWhisperModel: () -> Unit = {},
    onCancelWhisperModel: () -> Unit = {},
    onDeleteWhisperModel: () -> Unit = {}
) {
    val focusManager = LocalFocusManager.current
    var draftName by remember(preferences.userName) { mutableStateOf(preferences.userName) }
    var showReciterPicker by remember { mutableStateOf(false) }
    val selectedReciter = remember(preferences.selectedReciterId) {
        QuranReciters.byId(preferences.selectedReciterId)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp)
        ) {
            Text(
                text = "Görünüm ve Okuma Ayarları",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "İsminiz, tema, Türkçe meâl ve Arapça mushaf yazı boyutunu özelleştirin.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = "Adınız (Selamlama)",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { if (it.length <= 40) draftName = it },
                    placeholder = { Text("Örn: Ahmet") },
                    leadingIcon = { Icon(Icons.Outlined.Person, contentDescription = null) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            onUserNameSave(draftName.trim())
                            focusManager.clearFocus()
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_name_input")
                )
                Button(
                    onClick = {
                        onUserNameSave(draftName.trim())
                        focusManager.clearFocus()
                    },
                    enabled = draftName.trim() != preferences.userName.trim(),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("settings_save_name_button")
                ) {
                    Text("Kaydet")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            ManuscriptDivider()
            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Tema Seçimi",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = preferences.themeMode == mode,
                        onClick = { onThemeModeChange(mode) },
                        label = { Text(mode.labelTr) },
                        modifier = Modifier.testTag("theme_chip_${mode.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            ManuscriptDivider()
            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Türkçe Meâl Göster",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Türkiye Diyanet Vakfı (ayet bazlı) meâli isteğe bağlı gösterilir.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = preferences.showTurkishTranslation,
                    onCheckedChange = onShowTranslationChange,
                    modifier = Modifier.testTag("toggle_translation_switch")
                )
            }

            Spacer(modifier = Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Arapça Yazı Boyutu",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${preferences.arabicFontSizeSp.toInt()} sp",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Slider(
                value = preferences.arabicFontSizeSp,
                onValueChange = onArabicFontSizeChange,
                valueRange = 20f..42f,
                modifier = Modifier.testTag("arabic_font_slider")
            )
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Text(
                    text = "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ",
                    style = arabicTermTextStyle(preferences.arabicFontSizeSp.coerceAtMost(36f)),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            ManuscriptDivider()
            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Varsayılan Kâri (Okuyucu)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${selectedReciter.nameTr} (${selectedReciter.styleTr})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                androidx.compose.material3.OutlinedButton(
                    onClick = { showReciterPicker = true },
                    modifier = Modifier.testTag("settings_pick_reciter_button")
                ) {
                    Text("Değiştir")
                }
            }

            if (whisperModelState != null) {
                Spacer(modifier = Modifier.height(16.dp))
                ManuscriptDivider()
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Canlı Takip Sinir Ağı Modeli",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                com.example.ui.screens.teacher.WhisperModelSetupCard(
                    modelState = whisperModelState,
                    onDownloadClick = onDownloadWhisperModel,
                    onCancelClick = onCancelWhisperModel,
                    onDeleteClick = onDeleteWhisperModel
                )
            }
        }
    }

    if (showReciterPicker) {
        ReciterPickerBottomSheet(
            selectedReciterId = preferences.selectedReciterId,
            onReciterSelected = { reciter ->
                onReciterChange(reciter.id)
                showReciterPicker = false
            },
            onDismiss = { showReciterPicker = false }
        )
    }
}
