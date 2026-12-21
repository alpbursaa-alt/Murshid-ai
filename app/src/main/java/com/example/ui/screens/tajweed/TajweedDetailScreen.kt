package com.example.ui.screens.tajweed

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.engine.AudioPlaybackState
import com.example.domain.model.TajweedQuizQuestion
import com.example.domain.model.TajweedTopic
import com.example.ui.components.ManuscriptDivider
import com.example.ui.theme.MurshidThemeTokens
import com.example.ui.theme.arabicTermTextStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TajweedDetailScreen(
    topicId: String,
    viewModel: TajweedViewModel,
    onBack: () -> Unit,
    onPracticeWithTeacher: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val topic = state.allTopics.firstOrNull { it.id == topicId }
    val extended = MurshidThemeTokens.extended

    DisposableEffect(Unit) {
        onDispose {
            viewModel.stopAudio()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back)
                    )
                }
            },
            title = {
                Text(
                    text = topic?.titleTr?.substringBefore(" (") ?: "Tecvid Dersi",
                    style = MaterialTheme.typography.titleLarge
                )
            }
        )

        if (topic == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Ders bulunamadı.", style = MaterialTheme.typography.bodyMedium)
            }
            return@Column
        }

        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 840.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Hero Title & Explanation Card
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(0.75.dp, extended.goldAccent.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = extended.goldAccent.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "${topic.orderIndex}. Ders • ${topic.level.titleTr}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = extended.goldAccent,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest
                                ) {
                                    Text(
                                        text = topic.category.titleTr,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                Text(
                                    text = topic.subtitleArabic,
                                    style = arabicTermTextStyle(30f),
                                    color = MaterialTheme.colorScheme.primary,
                                    textAlign = TextAlign.Center
                                )
                            }
                            Text(
                                text = topic.titleTr,
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            ManuscriptDivider()
                            Text(
                                text = topic.detailedExplanationTr,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Source Traceability & Review Status Card
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                                contentDescription = null,
                                tint = extended.goldAccent,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = "Kaynak ve İnceleme Durumu",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = topic.sourceReferenceTr,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Verified,
                                        contentDescription = null,
                                        tint = extended.statusActiveText,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = topic.reviewStatusTr,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = extended.statusActiveText
                                    )
                                }
                            }
                        }
                    }
                }

                // Articulation Point Card
                if (topic.articulationPointTr.isNotBlank()) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.RecordVoiceOver,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = "Çıkış Noktası (Mahreç Özeti)",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = topic.articulationPointTr,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // Interactive Schematic Makharij Diagram inside Makharij Lesson
                if (topic.id == "makharij") {
                    item {
                        InteractiveMakharijExplorerCard(
                            selectedZone = state.selectedZone,
                            selectedLetter = state.selectedLetter,
                            onSelectZone = viewModel::selectZone,
                            onSelectLetter = viewModel::selectLetter
                        )
                    }
                }

                // Verified Reference Audio Card
                item {
                    ReferenceAudioCard(
                        topic = topic,
                        playbackState = playbackState,
                        onPlay = { url, keyId -> viewModel.playReferenceAudio(url, keyId) },
                        onStop = viewModel::stopAudio
                    )
                }

                // Key Letters & Rules
                item {
                    Text(
                        text = "Harfler ve Temel Kurallar",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                items(topic.keyLettersOrRules.size) { idx ->
                    val rule = topic.keyLettersOrRules[idx]
                    val ruleKeyId = 1000 + topic.orderIndex * 10 + idx
                    val isThisRulePlaying = playbackState is AudioPlaybackState.Playing &&
                        (playbackState as AudioPlaybackState.Playing).ayahGlobalNumber == ruleKeyId
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                Text(
                                    text = rule.arabicLetters,
                                    style = arabicTermTextStyle(24f),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Text(
                                text = rule.titleTr,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = rule.descriptionTr,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!rule.verifiedAyahRefTr.isNullOrBlank()) {
                                Text(
                                    text = "Ayet kaynağı: ${rule.verifiedAyahRefTr}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extended.goldAccent
                                )
                            }
                            if (!rule.referenceAudioUrl.isNullOrBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        if (isThisRulePlaying) viewModel.stopAudio()
                                        else viewModel.playReferenceAudio(rule.referenceAudioUrl, ruleKeyId)
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isThisRulePlaying) Icons.Filled.Stop else Icons.AutoMirrored.Outlined.VolumeUp,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (isThisRulePlaying) "Durdur" else "Örnek Kaydı Dinle",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }
                }

                // Common Mistakes
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Sık Yapılan Hatalar",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            topic.commonMistakesTr.forEach { mistake ->
                                Text(
                                    text = "• $mistake",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Listening & Repetition Practice Card
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Dinleme ve Tekrar Alıştırması",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = extended.statusActiveBg.copy(alpha = 0.6f)
                                ) {
                                    Text(
                                        text = "${topic.repetitionsCompleted} tekrar",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = extended.statusActiveText,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            topic.practiceStepsTr.forEachIndexed { i, step ->
                                Text(
                                    text = "${i + 1}. $step",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedButton(
                                onClick = { viewModel.incrementRepetition(topic) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("tajweed_add_repetition_button")
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("+1 Tekrar Tamamladım", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }

                // Short Assessment Quiz Card
                if (topic.quizQuestions.isNotEmpty()) {
                    item {
                        TajweedQuizCard(
                            topic = topic,
                            onSubmitResult = { score, total ->
                                viewModel.submitQuizResult(topic, score, total)
                            }
                        )
                    }
                }

                // Connect to Live Quran Teacher
                item {
                    OutlinedButton(
                        onClick = onPracticeWithTeacher,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("tajweed_live_teacher_button")
                    ) {
                        Icon(Icons.Filled.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Canlı Kur'an Hocası ile Pratik Yap", style = MaterialTheme.typography.labelLarge)
                    }
                }

                // Mark Completed Toggle
                item {
                    Button(
                        onClick = { viewModel.toggleTopicCompleted(topic) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (topic.isCompleted) extended.statusActiveText else MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("tajweed_mark_complete_button")
                    ) {
                        Icon(
                            imageVector = if (topic.isCompleted) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = if (topic.isCompleted) "Tamamlandı Olarak İşaretli" else "Dersi Tamamladım",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun ReferenceAudioCard(
    topic: TajweedTopic,
    playbackState: AudioPlaybackState,
    onPlay: (url: String, keyId: Int) -> Unit,
    onStop: () -> Unit
) {
    val extended = MurshidThemeTokens.extended
    val lessonAudioKey = topic.orderIndex
    val isLoading = playbackState is AudioPlaybackState.Loading && playbackState.ayahGlobalNumber == lessonAudioKey
    val isPlaying = playbackState is AudioPlaybackState.Playing && playbackState.ayahGlobalNumber == lessonAudioKey
    val errorMsg = (playbackState as? AudioPlaybackState.Error)?.messageTr

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(0.75.dp, extended.goldAccent.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Doğrulanmış Referans Ses Kaydı",
                style = MaterialTheme.typography.titleMedium
            )
            if (topic.referenceAudioUrl.isNullOrBlank()) {
                Text(
                    text = "Bu ders için doğrulanmış kâri ses kaydı henüz eklenmemiştir. İsterseniz Canlı Kur'an Hocası ile pratik yapabilirsiniz.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = topic.referenceAudioLabelTr ?: "Doğrulanmış Referans Kâri Kaydı",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = {
                        if (isPlaying || isLoading) onStop()
                        else onPlay(topic.referenceAudioUrl, lessonAudioKey)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("tajweed_play_audio_button")
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when {
                            isLoading -> "Yükleniyor..."
                            isPlaying -> "Kaydı Durdur"
                            else -> "Referans Kaydı Dinle"
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                if (!errorMsg.isNullOrBlank()) {
                    Text(
                        text = errorMsg,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun TajweedQuizCard(
    topic: TajweedTopic,
    onSubmitResult: (score: Int, total: Int) -> Unit
) {
    val extended = MurshidThemeTokens.extended
    val selectedAnswers = remember(topic.id) { mutableStateMapOf<String, Int>() }
    var submitted by remember(topic.id) { mutableStateOf(false) }
    val allAnswered = topic.quizQuestions.all { selectedAnswers.containsKey(it.id) }
    val currentScore = topic.quizQuestions.count { selectedAnswers[it.id] == it.correctOptionIndex }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Quiz,
                        contentDescription = null,
                        tint = extended.goldAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Kısa Değerlendirme Testi",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                if (topic.quizTotalQuestions > 0) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = extended.statusActiveBg.copy(alpha = 0.55f)
                    ) {
                        Text(
                            text = "En iyi: ${topic.quizBestScore}/${topic.quizTotalQuestions}",
                            style = MaterialTheme.typography.labelSmall,
                            color = extended.statusActiveText,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            topic.quizQuestions.forEachIndexed { qIdx, question ->
                QuizQuestionBlock(
                    index = qIdx,
                    question = question,
                    selectedOption = selectedAnswers[question.id],
                    onSelectOption = { optIdx ->
                        if (!submitted) {
                            selectedAnswers[question.id] = optIdx
                        }
                    },
                    revealExplanation = selectedAnswers.containsKey(question.id)
                )
            }

            if (submitted) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = extended.statusActiveBg.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Test sonucu kaydedildi: $currentScore / ${topic.quizQuestions.size} doğru",
                        style = MaterialTheme.typography.titleSmall,
                        color = extended.statusActiveText,
                        modifier = Modifier.padding(12.dp)
                    )
                }
                OutlinedButton(
                    onClick = {
                        selectedAnswers.clear()
                        submitted = false
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text("Testi Tekrar Çöz")
                }
            } else {
                Button(
                    onClick = {
                        submitted = true
                        onSubmitResult(currentScore, topic.quizQuestions.size)
                    },
                    enabled = allAnswered,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("tajweed_submit_quiz_button")
                ) {
                    Text(
                        text = if (allAnswered) "Sonucu Kaydet ($currentScore/${topic.quizQuestions.size})"
                        else "Tüm Soruları Yanıtlayın (${selectedAnswers.size}/${topic.quizQuestions.size})"
                    )
                }
            }
        }
    }
}

@Composable
private fun QuizQuestionBlock(
    index: Int,
    question: TajweedQuizQuestion,
    selectedOption: Int?,
    onSelectOption: (Int) -> Unit,
    revealExplanation: Boolean
) {
    val extended = MurshidThemeTokens.extended
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "${index + 1}. ${question.questionTr}",
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface
        )
        if (!question.arabicPrompt.isNullOrBlank()) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Text(
                    text = question.arabicPrompt,
                    style = arabicTermTextStyle(22f),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        question.optionsTr.forEachIndexed { optIdx, optionText ->
            val isSelected = selectedOption == optIdx
            val isCorrect = optIdx == question.correctOptionIndex
            val bgColor = when {
                revealExplanation && isCorrect -> extended.statusActiveBg.copy(alpha = 0.7f)
                revealExplanation && isSelected && !isCorrect -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
                isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                else -> MaterialTheme.colorScheme.surfaceContainerLow
            }
            val borderColor = when {
                revealExplanation && isCorrect -> extended.statusActiveText
                revealExplanation && isSelected && !isCorrect -> MaterialTheme.colorScheme.error
                isSelected -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
            }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSelectOption(optIdx) }
                    .testTag("quiz_${question.id}_opt_$optIdx"),
                shape = RoundedCornerShape(10.dp),
                color = bgColor,
                border = BorderStroke(0.75.dp, borderColor)
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = optionText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
        if (revealExplanation) {
            Text(
                text = "Açıklama: ${question.explanationTr}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}
