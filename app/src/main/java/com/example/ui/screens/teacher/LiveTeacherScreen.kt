package com.example.ui.screens.teacher

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.engine.AudioPlaybackState
import com.example.domain.model.AnalysisMode
import com.example.domain.model.RecitationSessionState
import com.example.ui.components.LiveAudioWaveform
import com.example.ui.components.ManuscriptDivider
import com.example.ui.components.RubElHizbBadge
import com.example.ui.theme.MurshidThemeTokens

@Composable
fun LiveTeacherScreen(
    viewModel: LiveTeacherViewModel,
    onOpenTajweed: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val session by viewModel.session.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val noticeMessage by viewModel.noticeMessageTr.collectAsStateWithLifecycle()

    val extended = MurshidThemeTokens.extended
    val snackbarHostState = remember { SnackbarHostState() }
    var showPermissionRationale by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startSession()
        } else {
            showPermissionRationale = true
        }
    }

    LaunchedEffect(noticeMessage) {
        noticeMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearNotice()
        }
    }

    // Never leave microphone recording active when user leaves this screen
    DisposableEffect(Unit) {
        onDispose {
            viewModel.stopCaptureOnLeave()
        }
    }

    val isMockMode = session.mode == AnalysisMode.UI_TEST_MOCK
    val isActiveCapture = session.sessionState.isActiveCapture
    val isPaused = session.sessionState == RecitationSessionState.Paused
    val isConnecting = session.sessionState == RecitationSessionState.Connecting

    val startOrVerifyPermission = {
        if (isMockMode) {
            viewModel.startSession()
        } else {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                viewModel.startSession()
            } else {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header & Live Connection State
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Canlı Kur'an Hocası",
                                style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Kontrollü prototip: Fâtiha Suresi (${session.startAyah}–${session.endAyah}. ayetler)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        RubElHizbBadge(number = session.surahNumber, size = 40.dp)
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            text = session.sessionState.labelTr,
                            bg = when (session.sessionState) {
                                is RecitationSessionState.Error -> MaterialTheme.colorScheme.errorContainer
                                RecitationSessionState.Listening,
                                RecitationSessionState.AnalyzingSegment -> extended.statusActiveBg
                                RecitationSessionState.Paused,
                                RecitationSessionState.Connecting -> extended.statusPlannedBg
                                else -> extended.statusInfraBg
                            },
                            fg = when (session.sessionState) {
                                is RecitationSessionState.Error -> MaterialTheme.colorScheme.onErrorContainer
                                RecitationSessionState.Listening,
                                RecitationSessionState.AnalyzingSegment -> extended.statusActiveText
                                RecitationSessionState.Paused,
                                RecitationSessionState.Connecting -> extended.statusPlannedText
                                else -> extended.statusInfraText
                            }
                        )
                        Text(
                            text = session.connectionStatusTr,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Real Firebase AI Logic vs UI Test Mock Switcher
            item {
                AnalysisModeSwitcher(
                    selectedMode = session.mode,
                    onModeSelected = viewModel::setAnalysisMode
                )
            }

            // Active Ayah Card with Real-Time Word Highlighting (Primary Focal Point)
            item {
                val ayah = session.currentAyah
                val wordsForAyah = session.alignedWords.filter { it.ayahNumber == ayah?.numberInSurah }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, extended.goldAccent.copy(alpha = 0.6f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        when {
                            session.isLoadingAyahs -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(120.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator()
                                }
                            }
                            session.dataErrorTr != null -> {
                                Text(
                                    text = session.dataErrorTr.orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            ayah != null -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "Fâtiha • ${ayah.numberInSurah}. Ayet",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = extended.goldAccent
                                        )
                                        if (session.isRepeatingPassage &&
                                            session.repeatingAyahNumber == ayah.numberInSurah
                                        ) {
                                            Text(
                                                text = "Tekrar Modu Açık",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                    Row {
                                        IconButton(
                                            onClick = viewModel::previousAyah,
                                            enabled = session.currentAyahIndex > 0
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                                contentDescription = "Önceki ayet"
                                            )
                                        }
                                        IconButton(
                                            onClick = viewModel::nextAyah,
                                            enabled = session.currentAyahIndex < session.selectedAyahs.lastIndex
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                                contentDescription = "Sonraki ayet"
                                            )
                                        }
                                    }
                                }

                                WordHighlightedArabicVerse(
                                    words = wordsForAyah,
                                    onWordClick = { word ->
                                        viewModel.askTeacherGuidance(
                                            questionTr = "Bu ayetteki '${word.textArabicUthmani}' kelimesini nasıl daha güzel telaffuz edebilirim?"
                                        )
                                    }
                                )

                                if (ayah.translationTurkish.isNotBlank()) {
                                    ManuscriptDivider()
                                    Text(
                                        text = ayah.translationTurkish,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    val isPlayingThis = playbackState is AudioPlaybackState.Playing &&
                                        (playbackState as AudioPlaybackState.Playing).ayahNumber == ayah.numberInSurah &&
                                        (playbackState as AudioPlaybackState.Playing).surahNumber == ayah.surahNumber
                                    OutlinedButton(
                                        onClick = { viewModel.playReferenceAudio() },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("teacher_play_reference_button")
                                    ) {
                                        Icon(
                                            imageVector = if (isPlayingThis) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (isPlayingThis) "Duraklat" else "Referans Ses",
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            if (session.isRepeatingPassage) viewModel.exitRepeatMode()
                                            else viewModel.repeatAyah(ayah.numberInSurah)
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("teacher_repeat_ayah_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Replay,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (session.isRepeatingPassage) "Tekrarı Kapat" else "Ayeti Tekrarla",
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Al-Fatiha Ayah Range Selector (compact, secondary to Arabic recitation)
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Ayet Aralığı (Fâtiha Suresi)",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "%${(session.progressFraction * 100).toInt()} ilerleme",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        LinearProgressIndicator(
                            progress = { session.progressFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp),
                            color = extended.goldAccent,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                        AlFatihaRangeSelector(
                            selectedStart = session.startAyah,
                            selectedEnd = session.endAyah,
                            onSelectRange = viewModel::selectAyahRange
                        )
                    }
                }
            }

            // Listening Animation + Start / Pause / Resume / Stop Controls
            item {
                val pulseTransition = rememberInfiniteTransition(label = "mic_pulse")
                val pulseScale by pulseTransition.animateFloat(
                    initialValue = 1f,
                    targetValue = if (isActiveCapture) 1.12f else 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(900),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "pulse_scale"
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = when {
                                    isActiveCapture -> if (isMockMode) "Simülasyon Akıyor" else "Tilavet Dinleniyor"
                                    isPaused -> "Oturum Duraklatıldı"
                                    isConnecting -> "Bağlanıyor..."
                                    else -> "Oturum Hazır"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isActiveCapture) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${formatRecitationTime(session.elapsedSeconds)} • ${String.format("%.0f", session.decibels)} dB • ${session.processedSegmentCount} bölüm",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        LiveAudioWaveform(
                            levels = session.telemetryLevels,
                            isActive = isActiveCapture
                        )

                        Box(contentAlignment = Alignment.Center) {
                            if (isActiveCapture) {
                                Box(
                                    modifier = Modifier
                                        .size(78.dp)
                                        .scale(pulseScale)
                                        .background(
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                            shape = CircleShape
                                        )
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .background(
                                        color = if (isActiveCapture) MaterialTheme.colorScheme.primary
                                        else if (isPaused) extended.goldAccent
                                        else MaterialTheme.colorScheme.primary,
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = when {
                                        isActiveCapture -> Icons.Filled.Mic
                                        isPaused -> Icons.Filled.Pause
                                        else -> Icons.Filled.Mic
                                    },
                                    contentDescription = stringResource(R.string.cd_microphone),
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }

                        // Explicit Start / Pause / Resume / Stop row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            when {
                                !isActiveCapture && !isPaused -> {
                                    Button(
                                        onClick = startOrVerifyPermission,
                                        enabled = !session.isLoadingAyahs && session.selectedAyahs.isNotEmpty(),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("session_start_button")
                                    ) {
                                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            if (isMockMode) "UI Test Oturumunu Başlat" else "Oturumu Başlat"
                                        )
                                    }
                                }
                                isActiveCapture -> {
                                    OutlinedButton(
                                        onClick = viewModel::pauseSession,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("session_pause_button")
                                    ) {
                                        Icon(Icons.Filled.Pause, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Duraklat")
                                    }
                                    Button(
                                        onClick = viewModel::stopSession,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.error
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("session_stop_button")
                                    ) {
                                        Icon(Icons.Filled.Stop, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Durdur")
                                    }
                                }
                                isPaused -> {
                                    Button(
                                        onClick = viewModel::resumeSession,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("session_resume_button")
                                    ) {
                                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Devam Et")
                                    }
                                    OutlinedButton(
                                        onClick = viewModel::stopSession,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("session_stop_button")
                                    ) {
                                        Icon(Icons.Filled.Stop, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Durdur")
                                    }
                                }
                            }
                        }

                        Text(
                            text = "Gizlilik: Mikrofon yalnızca siz Başlat'a dokunduğunuzda açılır; arka planda sürekli kayıt yapılmaz.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )

                        val errorState = session.sessionState as? RecitationSessionState.Error
                        if (errorState != null) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = errorState.messageTr,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = viewModel::clearError) {
                                        Text("Kapat")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Streaming AI Teacher Guidance Panel
            item {
                TeacherGuidanceCard(
                    streamText = session.teacherStreamText,
                    isResponding = session.isTeacherResponding,
                    isMockMode = isMockMode,
                    messages = session.teacherMessages,
                    onAskGuidance = { q -> viewModel.askTeacherGuidance(questionTr = q) }
                )
            }

            // Timestamped Feedback Panel Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Zaman Damgalı Geri Bildirim (${session.findings.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                    TextButton(onClick = onOpenTajweed) {
                        Text("Tecvid Akademisi")
                    }
                }
            }

            if (session.findings.isEmpty()) {
                item {
                    SessionEmptyFindingsCard(isMockMode = isMockMode)
                }
            } else {
                items(session.findings, key = { it.id }) { finding ->
                    RecitationFindingCard(
                        finding = finding,
                        onListenReference = {
                            viewModel.playReferenceAudio(finding.surahNumber, finding.ayahNumber)
                        },
                        onRepeatAyah = {
                            viewModel.repeatAyah(finding.ayahNumber)
                        },
                        onAskTeacher = {
                            viewModel.askTeacherGuidance(
                                questionTr = "Bu geri bildirimi bana sade şekilde tekrar açıklar mısınız?",
                                finding = finding
                            )
                        }
                    )
                }
            }

            // Transparent Integrity Footer
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = extended.statusPlannedBg.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = extended.statusPlannedText,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Dürüstlük Notu: Uzmanlaşmış Kur'an ASR ve akustik Tecvid/Mahreç modelleri ayrı arayüzler arkasında planlanmaktadır. Bu aşamada belirsiz veya eksik analiz sonuçları kesin hata olarak sunulmaz.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp)
        )
    }

    if (showPermissionRationale) {
        AlertDialog(
            onDismissRequest = { showPermissionRationale = false },
            title = { Text("Mikrofon İzni Gerekli") },
            text = { Text(stringResource(R.string.mic_permission_rationale)) },
            confirmButton = {
                Button(onClick = {
                    showPermissionRationale = false
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }) {
                    Text(stringResource(R.string.mic_permission_grant))
                }
            },
            dismissButton = {
                TextButton(onClick = { showPermissionRationale = false }) {
                    Text("Vazgeç")
                }
            }
        )
    }
}

@Composable
private fun StatusPill(
    text: String,
    bg: androidx.compose.ui.graphics.Color,
    fg: androidx.compose.ui.graphics.Color
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = fg,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
