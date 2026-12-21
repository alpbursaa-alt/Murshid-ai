package com.example.ui.screens.memorization

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.domain.model.RecallGrade
import com.example.ui.components.ManuscriptDivider
import com.example.ui.theme.MurshidThemeTokens
import com.example.ui.theme.quranArabicTextStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WordCompletionExerciseView(
    state: MemorizationUiState,
    onSelectOption: (String) -> Unit,
    onNextQuestion: () -> Unit,
    onSaveSummary: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = MurshidThemeTokens.extended
    val question = state.wordQuestion

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Oturum Doğruluğu: %${state.sessionAccuracyPercent} (${state.sessionCorrectCount}/${state.sessionTotalCount})",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Text(
                        text = "${state.selectedSurahNameTr} ${state.startAyah}–${state.endAyah}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (question == null) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Bu ayet aralığında boşluk doldurma sorusu üretmek için en az iki kelimelik doğrulanmış bir ayet gerekir.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, extended.goldAccent.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "${state.selectedSurahNameTr} • ${question.ayah.numberInSurah}. Ayet • Eksik Kelimeyi Seç",
                            style = MaterialTheme.typography.labelLarge,
                            color = extended.goldAccent
                        )

                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                question.words.forEachIndexed { idx, word ->
                                    val isBlank = idx == question.blankIndex
                                    val shownText = when {
                                        !isBlank -> word
                                        question.selectedOption != null -> question.correctWord
                                        else -> "________"
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = when {
                                            !isBlank -> MaterialTheme.colorScheme.surfaceContainerLow
                                            question.isCorrect == true -> extended.statusActiveBg
                                            question.isCorrect == false -> MaterialTheme.colorScheme.errorContainer
                                            else -> MaterialTheme.colorScheme.primaryContainer
                                        }
                                    ) {
                                        Text(
                                            text = shownText,
                                            style = quranArabicTextStyle(27f),
                                            color = when {
                                                !isBlank -> MaterialTheme.colorScheme.onSurface
                                                question.isCorrect == true -> extended.statusActiveText
                                                question.isCorrect == false -> MaterialTheme.colorScheme.onErrorContainer
                                                else -> MaterialTheme.colorScheme.primary
                                            },
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }

                        ManuscriptDivider()

                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            question.options.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    pair.forEach { option ->
                                        val isPicked = question.selectedOption == option
                                        val isAnswer = option == question.correctWord
                                        val containerColor = when {
                                            question.selectedOption == null -> MaterialTheme.colorScheme.surfaceContainerLow
                                            isAnswer -> extended.statusActiveBg
                                            isPicked -> MaterialTheme.colorScheme.errorContainer
                                            else -> MaterialTheme.colorScheme.surfaceContainerLow
                                        }
                                        val borderColor = when {
                                            question.selectedOption == null -> MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                            isAnswer -> extended.statusActiveText
                                            isPicked -> MaterialTheme.colorScheme.error
                                            else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                                        }
                                        Surface(
                                            onClick = { onSelectOption(option) },
                                            enabled = question.selectedOption == null,
                                            shape = MaterialTheme.shapes.medium,
                                            color = containerColor,
                                            border = BorderStroke(1.dp, borderColor),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("word_option_$option")
                                        ) {
                                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                                Text(
                                                    text = option,
                                                    style = quranArabicTextStyle(26f),
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    textAlign = TextAlign.Center,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(vertical = 12.dp, horizontal = 8.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (question.selectedOption != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (question.isCorrect == true) Icons.Outlined.CheckCircle
                                    else Icons.Outlined.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (question.isCorrect == true) extended.statusActiveText
                                    else MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = if (question.isCorrect == true) {
                                        "Tebrikler! Doğru kelimeyi seçtiniz."
                                    } else {
                                        "Doğrusu yukarıda vurgulandı. Bir sonraki soruda tekrar deneyin."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onNextQuestion,
                                modifier = Modifier.weight(1f).testTag("word_next_question_button")
                            ) {
                                Text("Sonraki Soru")
                            }
                            OutlinedButton(
                                onClick = onSaveSummary,
                                enabled = state.sessionTotalCount > 0,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Kaydet")
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
internal fun RandomAyahTestView(
    state: MemorizationUiState,
    onSetTransitionMode: (Boolean) -> Unit,
    onRevealAnswer: () -> Unit,
    onGrade: (RecallGrade) -> Unit,
    onSkipNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = MurshidThemeTokens.extended
    val q = state.randomQuestion

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = !state.isTransitionTestMode,
                    onClick = { onSetTransitionMode(false) },
                    label = { Text("Rastgele Devam") }
                )
                FilterChip(
                    selected = state.isTransitionTestMode,
                    onClick = { onSetTransitionMode(true) },
                    label = { Text("Ayet Geçiş Testi") }
                )
            }
        }

        if (q == null) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Rastgele test için seçili surede doğrulanmış yerel ayet bulunamadı.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, extended.goldAccent.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (q.isTransitionMode) {
                                "${state.selectedSurahNameTr} • ${q.promptAyah.numberInSurah}. Ayet Sonundan Sonraki Ayete Geçiş"
                            } else {
                                "${state.selectedSurahNameTr} • ${q.promptAyah.numberInSurah}. Ayetten Devam Et"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = extended.goldAccent,
                            textAlign = TextAlign.Center
                        )

                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                Text(
                                    text = q.promptTextArabic,
                                    style = quranArabicTextStyle(29f),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp)
                                )
                            }
                        }

                        Text(
                            text = if (q.targetNextAyah != null) {
                                "Hafızanızdan ${q.targetNextAyah.numberInSurah}. ayetin ${if (q.isTransitionMode) "başlangıcını" else "tamamını"} okuyun."
                            } else {
                                "Hafızanızdan bu ayetin tamamını okuyun."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )

                        if (state.isRandomAnswerRevealed) {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = extended.statusActiveBg.copy(alpha = 0.7f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = q.targetNextAyah?.let { "Doğrulanmış ${it.numberInSurah}. Ayet" } ?: "Doğrulanmış Ayet",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = extended.statusActiveText
                                    )
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                        Text(
                                            text = q.expectedAnswerArabic,
                                            style = quranArabicTextStyle(28f),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    val meal = q.targetNextAyah?.translationTurkish ?: q.promptAyah.translationTurkish
                                    if (meal.isNotBlank()) {
                                        Text(
                                            text = meal,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }

                            Text(
                                text = "Doğru hatırladınız mı?",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                RecallGrade.entries.forEach { grade ->
                                    val isPositive = grade == RecallGrade.GOOD || grade == RecallGrade.EASY
                                    if (isPositive) {
                                        Button(
                                            onClick = { onGrade(grade) },
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (grade == RecallGrade.EASY) extended.statusActiveText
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
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(grade.shortLabelTr, maxLines = 1, style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onRevealAnswer,
                                    modifier = Modifier.weight(1f).testTag("random_reveal_answer_button")
                                ) {
                                    Icon(Icons.Outlined.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Cevabı Göster")
                                }
                                OutlinedButton(onClick = onSkipNext) {
                                    Icon(Icons.Outlined.Shuffle, contentDescription = "Başka ayet")
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}
