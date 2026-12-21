package com.example.ui.screens.memorization

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.domain.engine.AudioPlaybackState
import com.example.domain.engine.HifzExerciseGenerator
import com.example.domain.model.HifzLearningMode
import com.example.domain.model.HintStage
import com.example.domain.model.MemorizationEntry
import com.example.domain.model.MistakeType
import com.example.domain.model.RecallGrade
import com.example.ui.components.ManuscriptDivider
import com.example.ui.components.RubElHizbBadge
import com.example.ui.theme.MurshidThemeTokens
import com.example.ui.theme.quranArabicTextStyle

@Composable
internal fun NewSessionSetupView(
    state: MemorizationUiState,
    onOpenSurahPicker: () -> Unit,
    onUpdateRange: (Int, Int) -> Unit,
    onSelectLearningMode: (HifzLearningMode) -> Unit,
    onStartSession: () -> Unit,
    onSavePlan: (title: String, dailyNew: Int, dailyRev: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val maxAyah = state.allSurahAyahs.maxOfOrNull { it.numberInSurah } ?: 7
    var planTitle by remember { mutableStateOf("") }
    var dailyNew by remember { mutableIntStateOf(2) }
    var dailyRev by remember { mutableIntStateOf(5) }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(onClick = onOpenSurahPicker)
                    .testTag("hifz_setup_surah_picker"),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RubElHizbBadge(number = state.selectedSurahNumber, size = 36.dp)
                        Column {
                            Text("${state.selectedSurahNameTr} Suresi", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Yerel doğrulanmış ayet sayısı: $maxAyah",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(Icons.Outlined.UnfoldMore, contentDescription = "Sure değiştir")
                }
            }
        }

        // Ayah Range Steppers
        item {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Ayet Aralığı Seçimi", style = MaterialTheme.typography.titleSmall)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        CompactStepper(
                            label = "Başlangıç",
                            value = state.startAyah,
                            onDecrease = { onUpdateRange((state.startAyah - 1).coerceAtLeast(1), state.endAyah) },
                            onIncrease = { onUpdateRange((state.startAyah + 1).coerceAtMost(state.endAyah), state.endAyah) }
                        )
                        CompactStepper(
                            label = "Bitiş",
                            value = state.endAyah,
                            onDecrease = { onUpdateRange(state.startAyah, (state.endAyah - 1).coerceAtLeast(state.startAyah)) },
                            onIncrease = { onUpdateRange(state.startAyah, (state.endAyah + 1).coerceAtMost(maxAyah)) }
                        )
                    }
                }
            }
        }

        // 4 Learning Modes
        item {
            Text("Çalışma Modu", style = MaterialTheme.typography.titleSmall)
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                HifzLearningMode.entries.forEach { mode ->
                    val selected = mode == state.learningMode
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .clickable { onSelectLearningMode(mode) },
                        shape = MaterialTheme.shapes.medium,
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(
                            width = if (selected) 1.dp else 0.75.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                        )
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(mode.titleTr, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = mode.descriptionTr,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        item {
            Button(
                onClick = onStartSession,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hifz_launch_session_button")
            ) {
                Text("Seçili Aralıkla Oturumu Başlat (${state.startAyah}–${state.endAyah})")
            }
        }

        item { ManuscriptDivider() }

        // Save Personalized Plan Form
        item {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Bu Aralığı Kişisel Plan Olarak Kaydet", style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(
                        value = planTitle,
                        onValueChange = { planTitle = it },
                        label = { Text("Plan Adı (isteğe bağlı)") },
                        placeholder = { Text("Örn: Sabah Fâtiha Tekrarı") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        CompactStepper(
                            label = "Günlük Yeni",
                            value = dailyNew,
                            onDecrease = { dailyNew = (dailyNew - 1).coerceAtLeast(1) },
                            onIncrease = { dailyNew = (dailyNew + 1).coerceAtMost(15) }
                        )
                        CompactStepper(
                            label = "Günlük Tekrar",
                            value = dailyRev,
                            onDecrease = { dailyRev = (dailyRev - 1).coerceAtLeast(1) },
                            onIncrease = { dailyRev = (dailyRev + 1).coerceAtMost(30) }
                        )
                    }
                    OutlinedButton(
                        onClick = { onSavePlan(planTitle, dailyNew, dailyRev) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Kişisel Planı Kaydet")
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HiddenVerseTestView(
    state: MemorizationUiState,
    currentEntry: MemorizationEntry?,
    playbackState: AudioPlaybackState,
    onSelectLearningMode: (HifzLearningMode) -> Unit,
    onAdvanceHint: () -> Unit,
    onToggleReveal: () -> Unit,
    onToggleWordMask: () -> Unit,
    onToggleSingleWord: (Int) -> Unit,
    onRevealAllWords: () -> Unit,
    onToggleTranslationHint: () -> Unit,
    onIncrementRepetition: () -> Unit,
    onPlayAudio: () -> Unit,
    onPrevAyah: () -> Unit,
    onNextAyah: () -> Unit,
    onSelectMistakeType: (MistakeType) -> Unit,
    onGrade: (RecallGrade) -> Unit,
    onOpenVoiceTeacher: () -> Unit,
    onSaveSummary: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = MurshidThemeTokens.extended
    val ayah = state.currentAyah ?: return

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 4-Mode Strip
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HifzLearningMode.entries.forEach { mode ->
                    FilterChip(
                        selected = state.learningMode == mode,
                        onClick = { onSelectLearningMode(mode) },
                        label = { Text(mode.titleTr) }
                    )
                }
            }
        }

        // Session Live Accuracy Strip
        item {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Oturum: ${state.sessionTotalCount} • Doğruluk: %${state.sessionAccuracyPercent}",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Text(
                        text = "Metin: ${state.sessionTextualMistakeCount} • Belirsiz: ${state.sessionUncertainPronunciationCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Main Verse Card
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, extended.goldAccent.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "${state.selectedSurahNameTr} • ${ayah.numberInSurah}. Ayet",
                                style = MaterialTheme.typography.labelLarge,
                                color = extended.goldAccent
                            )
                            Text(
                                text = currentEntry?.let {
                                    "${it.status.labelTr} • Güven %${(it.confidence * 100).toInt()}"
                                } ?: "Yeni Ayet",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = state.hintStage.labelTr,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    // Verse display area: supports full hide, progressive hint, and interactive word masking
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                state.isWordMaskActive -> {
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            ayah.wordsArabic.forEachIndexed { idx, word ->
                                                val isHidden = idx in state.hiddenWordIndices
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = if (isHidden) MaterialTheme.colorScheme.primaryContainer
                                                    else MaterialTheme.colorScheme.surfaceContainerLowest,
                                                    border = BorderStroke(0.75.dp, extended.goldAccent.copy(alpha = 0.5f)),
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .clickable { onToggleSingleWord(idx) }
                                                ) {
                                                    Text(
                                                        text = if (isHidden) "  • • •  " else word,
                                                        style = quranArabicTextStyle(26f),
                                                        color = if (isHidden) MaterialTheme.colorScheme.primary
                                                        else MaterialTheme.colorScheme.onSurface,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                state.hintStage == HintStage.HIDDEN -> {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.VisibilityOff,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(28.dp)
                                        )
                                        Text(
                                            text = "Ayeti hafızanızdan okuyun, zorlanırsanız kademeli ipucu açın.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                                else -> {
                                    val hintText = HifzExerciseGenerator.buildProgressiveHintText(ayah, state.hintStage).orEmpty()
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                        Text(
                                            text = hintText,
                                            style = quranArabicTextStyle(29f),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (state.showTranslationHint && ayah.translationTurkish.isNotBlank()) {
                        Text(
                            text = ayah.translationTurkish,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }

                    // Progressive Hint & Masking Controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onAdvanceHint,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("hifz_progressive_hint_button")
                        ) {
                            Icon(Icons.Outlined.Lightbulb, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("İpucu Aç", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = onToggleReveal,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (state.isVerseRevealed) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (state.isVerseRevealed) "Gizle" else "Göster", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onToggleWordMask,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (state.isWordMaskActive) "Maskeyi Kapat" else "Kelime Gizle",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        OutlinedButton(
                            onClick = onToggleTranslationHint,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (state.showTranslationHint) "Meali Gizle" else "Meal İpucu",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }

                    if (state.isWordMaskActive && state.hiddenWordIndices.isNotEmpty()) {
                        TextButton(onClick = onRevealAllWords) {
                            Text("Tüm Gizli Kelimeleri Aç")
                        }
                    }

                    // Repetition Counter for Repetition Mode
                    if (state.learningMode == HifzLearningMode.REPETITION) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = extended.statusActiveBg.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Tekrar Sayacı: ${state.repetitionCount} / ${state.repetitionTarget}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = extended.statusActiveText
                                )
                                Button(onClick = onIncrementRepetition) {
                                    Text("+1 Tekrar")
                                }
                            }
                        }
                    }

                    // Navigation & Reference Audio & Voice Teacher Link
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onPrevAyah, enabled = state.currentAyahIndex > 0) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Önceki ayet")
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val isPlaying = playbackState is AudioPlaybackState.Playing &&
                                (playbackState as AudioPlaybackState.Playing).ayahGlobalNumber == ayah.globalNumber
                            TextButton(onClick = onPlayAudio) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (isPlaying) "Duraklat" else "Dinle")
                            }
                            TextButton(onClick = onOpenVoiceTeacher) {
                                Icon(Icons.Outlined.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Sesli Test")
                            }
                        }
                        IconButton(onClick = onNextAyah, enabled = state.currentAyahIndex < state.rangeAyahs.lastIndex) {
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Sonraki ayet")
                        }
                    }
                }
            }
        }

        // Mistake Type Distinction + Transparent SRS Grading
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Hata Türü Ayrımı (isteğe bağlı)",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "Metin hatırlama hataları tekrar aralığını kısaltır; belirsiz telaffuz notları ise kesin metin hatası sayılmaz.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MistakeType.entries.forEach { type ->
                            FilterChip(
                                selected = state.selectedMistakeType == type,
                                onClick = { onSelectMistakeType(type) },
                                label = { Text(type.labelTr, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    Text(
                        text = "Hatırlama Güveni (Aralıklı Tekrar)",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        RecallGrade.entries.forEach { grade ->
                            val isForgot = grade == RecallGrade.FORGOT
                            val isEasy = grade == RecallGrade.EASY
                            if (isEasy || grade == RecallGrade.GOOD) {
                                Button(
                                    onClick = { onGrade(grade) },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isEasy) extended.statusActiveText
                                        else MaterialTheme.colorScheme.primary
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(grade.shortLabelTr, maxLines = 1, style = MaterialTheme.typography.labelMedium)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { onGrade(grade) },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isForgot) MaterialTheme.colorScheme.error else extended.goldAccent
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        grade.shortLabelTr,
                                        maxLines = 1,
                                        color = if (isForgot) MaterialTheme.colorScheme.error else extended.goldAccent,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = onSaveSummary,
                        enabled = state.sessionTotalCount > 0,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Oturumu Ezber Geçmişine Kaydet")
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun CompactStepper(
    label: String,
    value: Int,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDecrease) {
                Icon(Icons.Filled.Remove, contentDescription = "$label azalt")
            }
            Text(
                text = value.toString(),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
            IconButton(onClick = onIncrease) {
                Icon(Icons.Filled.Add, contentDescription = "$label artır")
            }
        }
    }
}
