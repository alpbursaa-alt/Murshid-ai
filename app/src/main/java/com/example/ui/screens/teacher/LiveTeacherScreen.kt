package com.example.ui.screens.teacher

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.engine.AudioPlaybackState
import com.example.domain.model.RecitationCaptureMode
import com.example.domain.model.RecitationSessionState
import com.example.ui.components.LiveAudioWaveform
import com.example.ui.components.EmptyOrErrorStateCard
import com.example.ui.theme.MurshidThemeTokens

@Composable
fun LiveTeacherScreen(
    viewModel: LiveTeacherViewModel,
    onOpenTajweed: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val session by viewModel.session.collectAsStateWithLifecycle()
    val whisperModelState by viewModel.whisperModelState.collectAsStateWithLifecycle()
    val fastConformerModelState by viewModel.fastConformerModelState.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val notice by viewModel.noticeMessageTr.collectAsStateWithLifecycle()
    val extended = MurshidThemeTokens.extended
    val snackbarHostState = remember { SnackbarHostState() }

    var showSurahPicker by remember { mutableStateOf(false) }
    var highlightedWordIndex by remember { mutableStateOf<Int?>(null) }

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (granted) {
            viewModel.startSession()
        }
    }

    // Never record in background when leaving screen
    DisposableEffect(Unit) {
        onDispose {
            viewModel.stopCaptureOnLeave()
        }
    }

    LaunchedEffect(notice) {
        notice?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearNotice()
        }
    }

    val isConnecting = session.sessionState == RecitationSessionState.Connecting
    val isRecording = session.sessionState == RecitationSessionState.Listening
    val isPaused = session.sessionState == RecitationSessionState.Paused
    val isAnalyzing = session.sessionState == RecitationSessionState.AnalyzingSegment
    val isWhisperReady = whisperModelState is com.example.data.engine.WhisperModelState.Ready
    val isFastReady = fastConformerModelState is com.example.data.engine.FastConformerModelState.Ready
    val isAnyModelReady = isWhisperReady || isFastReady
    val isDualRefereeReady = isWhisperReady && isFastReady
    val isAnyDownloading = whisperModelState is com.example.data.engine.WhisperModelState.Downloading ||
        fastConformerModelState is com.example.data.engine.FastConformerModelState.Downloading
    val canChangeSelection = !isConnecting && !isRecording && !isPaused && !isAnalyzing

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            item {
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
                            text = session.connectionStatusTr,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = when {
                            isRecording -> extended.statusActiveBg
                            isAnalyzing -> extended.statusPlannedBg
                            session.sessionState is RecitationSessionState.Error -> MaterialTheme.colorScheme.errorContainer
                            else -> MaterialTheme.colorScheme.surfaceContainerHigh
                        }
                    ) {
                        Text(
                            text = session.sessionState.labelTr,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = when {
                                isRecording -> extended.statusActiveText
                                isAnalyzing -> extended.statusPlannedText
                                session.sessionState is RecitationSessionState.Error -> MaterialTheme.colorScheme.onErrorContainer
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Capture mode selector (Ayah-by-Ayah vs Continuous VAD)
            item {
                CaptureModeSwitcher(
                    selectedMode = session.captureMode,
                    enabled = canChangeSelection,
                    onModeSelected = viewModel::setCaptureMode
                )
            }

            // Offline Dual-Model Referee Setup / Status Card (Tilawi FastConformer + Whisper Base Kur'an)
            item {
                DualRefereeSetupCard(
                    fastState = fastConformerModelState,
                    whisperState = whisperModelState,
                    onDownloadBoth = viewModel::downloadBothModels,
                    onDownloadFast = viewModel::downloadFastConformerModel,
                    onCancelFast = viewModel::cancelFastConformerModelDownload,
                    onDeleteFast = viewModel::deleteFastConformerModel,
                    onDownloadWhisper = viewModel::downloadWhisperModel,
                    onCancelWhisper = viewModel::cancelWhisperModelDownload,
                    onDeleteWhisper = viewModel::deleteWhisperModel
                )
            }

            // Error banner + One-Tap Retry if recording was preserved
            if (session.sessionState is RecitationSessionState.Error || session.canRetryLastSegment) {
                item {
                    val errMsg = (session.sessionState as? RecitationSessionState.Error)?.messageTr
                        ?: session.lastErrorMessageTr
                        ?: "Son ses kaydı analiz edilemedi."
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.errorContainer,
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = errMsg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (session.canRetryLastSegment) {
                                    Button(
                                        onClick = viewModel::retryLastSegment,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.error,
                                            contentColor = MaterialTheme.colorScheme.onError
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("retry_last_segment_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Kaydı Yeniden Analiz Et")
                                    }
                                }
                                TextButton(
                                    onClick = viewModel::clearError,
                                    colors = ButtonDefaults.textButtonColors(
                                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                                    ),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Kapat")
                                }
                            }
                        }
                    }
                }
            }

            // Loading / Data error states
            if (session.isLoadingAyahs) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            Text(
                                text = "Sure ayetleri yükleniyor…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else if (session.dataErrorTr != null && session.selectedAyahs.isEmpty()) {
                item {
                    EmptyOrErrorStateCard(
                        icon = Icons.Outlined.ErrorOutline,
                        titleTr = "Ayetler Yüklenemedi",
                        messageTr = session.dataErrorTr.orEmpty(),
                        actionLabelTr = "Tekrar Dene",
                        onActionClick = { viewModel.selectSurah(session.surahNumber) }
                    )
                }
            } else {
                // Current Ayah Word-by-Word Error Map Card (Hero priority)
                val activeAyah = session.currentAyah
                if (activeAyah != null) {
                    item {
                        val ayahWords = session.alignedWords.filter { it.ayahNumber == activeAyah.numberInSurah }
                        val currentPlaying = playbackState as? AudioPlaybackState.Playing
                        val isPlayingThis = currentPlaying != null &&
                            currentPlaying.surahNumber == activeAyah.surahNumber &&
                            currentPlaying.ayahNumber == activeAyah.numberInSurah

                        AlignedAyahDisplayCard(
                            surahNameTr = session.surahNameTr,
                            ayah = activeAyah,
                            words = ayahWords,
                            heardTranscriptArabic = session.lastHeardTranscriptArabic,
                            scorePercent = session.lastScorePercent,
                            lastResultWasClear = session.lastResultWasClear,
                            lastResultSummaryTr = session.lastResultSummaryTr,
                            modelNameUsed = session.analyzedByModelName,
                            refereeSummaryTr = session.refereeSummaryTr,
                            isPlayingReference = isPlayingThis,
                            isRepeatingThisAyah = session.isRepeatingPassage &&
                                session.repeatingAyahNumber == activeAyah.numberInSurah,
                            onWordTapped = { word ->
                                highlightedWordIndex = word.wordIndexInAyah
                            },
                            onPlayReference = {
                                if (isPlayingThis) {
                                    viewModel.stopReferenceAudio()
                                } else {
                                    viewModel.playReferenceAudio(activeAyah.surahNumber, activeAyah.numberInSurah)
                                }
                            },
                            onRepeatAyah = { viewModel.repeatAyah(activeAyah.numberInSurah) },
                            onAskGuidance = { viewModel.askTeacherGuidance() }
                        )
                    }

                    // Quick Ayah Navigation Row
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    highlightedWordIndex = null
                                    viewModel.previousAyah()
                                },
                                enabled = canChangeSelection && session.currentAyahIndex > 0,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Önceki")
                            }

                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 8.dp)
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                            ) {
                                session.selectedAyahs.forEach { ayah ->
                                    FilterChip(
                                        selected = ayah.numberInSurah == activeAyah.numberInSurah,
                                        enabled = canChangeSelection,
                                        onClick = {
                                            highlightedWordIndex = null
                                            viewModel.selectAyah(ayah.numberInSurah)
                                        },
                                        label = { Text("${ayah.numberInSurah}") }
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    highlightedWordIndex = null
                                    viewModel.nextAyah()
                                },
                                enabled = canChangeSelection && session.currentAyahIndex < session.selectedAyahs.lastIndex,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Sonraki")
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                // Live Audio Waveform & Primary Recording Controls
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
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
                                Text(
                                    text = if (isAnalyzing) "Özet hazırlanıyor…"
                                    else "${session.elapsedSeconds} sn • ${session.decibels.toInt()} dB",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (session.pendingQueueCount > 0) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = extended.statusPlannedBg
                                    ) {
                                        Text(
                                            text = "Kuyrukta: ${session.pendingQueueCount}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = extended.statusPlannedText,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }

                            LiveAudioWaveform(
                                levels = session.telemetryLevels,
                                isActive = isRecording,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                            )

                            if (isAnalyzing) {
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            // Primary Action Row
                            if (isConnecting) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Button(
                                        onClick = {},
                                        enabled = false,
                                        modifier = Modifier
                                            .weight(1.3f)
                                            .height(52.dp)
                                            .testTag("preparing_recitation_button"),
                                        shape = MaterialTheme.shapes.medium
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Model Hazırlanıyor…")
                                    }
                                    OutlinedButton(
                                        onClick = viewModel::stopSession,
                                        modifier = Modifier
                                            .weight(0.7f)
                                            .height(52.dp)
                                            .testTag("cancel_connecting_button"),
                                        shape = MaterialTheme.shapes.medium
                                    ) {
                                        Text("İptal")
                                    }
                                }
                            } else if (!isRecording && !isPaused && !isAnalyzing) {
                                Button(
                                    onClick = {
                                        highlightedWordIndex = null
                                        if (!isAnyModelReady) {
                                            viewModel.downloadBothModels()
                                        } else if (hasMicPermission) {
                                            viewModel.startSession()
                                        } else {
                                            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    },
                                    enabled = !isAnyDownloading &&
                                        whisperModelState !is com.example.data.engine.WhisperModelState.Checking &&
                                        fastConformerModelState !is com.example.data.engine.FastConformerModelState.Checking,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("start_recitation_button"),
                                    shape = MaterialTheme.shapes.medium
                                ) {
                                    Icon(Icons.Outlined.Mic, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        when {
                                            isAnyDownloading -> "Model İndiriliyor…"
                                            !isAnyModelReady -> "Önce Hakem Modellerini İndir (~194 MB)"
                                            session.captureMode == RecitationCaptureMode.AYAH_BY_AYAH ->
                                                "${session.currentAyah?.numberInSurah ?: 1}. Ayeti Canlı Oku"
                                            isDualRefereeReady -> "Canlı Takibi Başlat (Hakem Modu)"
                                            isFastReady -> "Canlı Takibi Başlat (Tilawi ONNX)"
                                            else -> "Canlı Takibi Başlat (Whisper ONNX)"
                                        }
                                    )
                                }
                            } else if (isRecording && session.captureMode == RecitationCaptureMode.AYAH_BY_AYAH) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = viewModel::submitAyahRecording,
                                        modifier = Modifier
                                            .weight(1.4f)
                                            .height(52.dp)
                                            .testTag("submit_ayah_check_button"),
                                        shape = MaterialTheme.shapes.medium,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        )
                                    ) {
                                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Bitir & Kontrol Et")
                                    }
                                    OutlinedButton(
                                        onClick = viewModel::stopSession,
                                        modifier = Modifier
                                            .weight(0.6f)
                                            .height(52.dp)
                                            .testTag("stop_recitation_button"),
                                        shape = MaterialTheme.shapes.medium
                                    ) {
                                        Icon(Icons.Outlined.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                    }
                                }
                            } else if (isRecording || isPaused) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { if (isPaused) viewModel.resumeSession() else viewModel.pauseSession() },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(52.dp)
                                            .testTag("pause_resume_button"),
                                        shape = MaterialTheme.shapes.medium
                                    ) {
                                        Icon(
                                            imageVector = if (isPaused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (isPaused) "Devam Et" else "Duraklat")
                                    }
                                    Button(
                                        onClick = viewModel::stopSession,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.error,
                                            contentColor = MaterialTheme.colorScheme.onError
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(52.dp)
                                            .testTag("stop_recitation_button"),
                                        shape = MaterialTheme.shapes.medium
                                    ) {
                                        Icon(Icons.Outlined.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Bitir")
                                    }
                                }
                            }
                        }
                    }
                }

                // Surah & Range Selector Card
                item {
                    AyahRangeCompactSelector(
                        surahNameTr = session.surahNameTr,
                        totalAyahCount = session.allAvailableAyahs.size.coerceAtLeast(1),
                        startAyah = session.startAyah,
                        endAyah = session.endAyah,
                        enabled = canChangeSelection,
                        onSelectRange = { s, e ->
                            highlightedWordIndex = null
                            viewModel.selectAyahRange(s, e)
                        },
                        onOpenSurahPicker = { showSurahPicker = true }
                    )
                }

                // Summary Strip of Word Results
                if (session.processedSegmentCount > 0) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatMiniChip(
                                label = "Doğru",
                                value = "${session.correctWordCount}",
                                bg = extended.statusActiveBg,
                                fg = extended.statusActiveText,
                                modifier = Modifier.weight(1f)
                            )
                            StatMiniChip(
                                label = "Hata",
                                value = "${session.mistakeCount}",
                                bg = MaterialTheme.colorScheme.errorContainer,
                                fg = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            StatMiniChip(
                                label = "Dikkat",
                                value = "${session.cautionCount}",
                                bg = extended.statusPlannedBg,
                                fg = extended.statusPlannedText,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Findings List
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Hata & Düzeltme Bulguları (${session.findings.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        TextButton(onClick = onOpenTajweed) {
                            Icon(Icons.Outlined.School, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Tecvid")
                        }
                    }
                }

                if (session.findings.isEmpty()) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Text(
                                text = "Henüz bulgu yok. Ayeti okuyup 'Bitir & Kontrol Et' dediğinizde her kelimenin durumu ve düzeltme önerileri burada listelenir. Belirsiz sesler asla kesin hata sayılmaz.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                } else {
                    items(session.findings, key = { it.id }) { finding ->
                        FindingCard(
                            finding = finding,
                            isHighlighted = highlightedWordIndex != null && finding.wordIndex == highlightedWordIndex,
                            onListenReference = {
                                viewModel.playReferenceAudio(finding.surahNumber, finding.ayahNumber)
                            },
                            onRepeatAyah = { viewModel.repeatAyah(finding.ayahNumber) },
                            onAskTeacher = { viewModel.askTeacherGuidance(finding = finding) }
                        )
                    }
                }

                // AI Teacher Guidance Chat Card
                item {
                    TeacherGuidanceCard(
                        streamText = session.teacherStreamText,
                        isResponding = session.isTeacherResponding,
                        messages = session.teacherMessages,
                        onQuickQuestion = { q -> viewModel.askTeacherGuidance(questionTr = q) }
                    )
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp)
        )
    }

    if (showSurahPicker) {
        SurahPickerBottomSheet(
            surahs = session.availableSurahs,
            cachedSurahNumbers = session.cachedSurahNumbers,
            selectedSurahNumber = session.surahNumber,
            onSurahSelected = { num ->
                showSurahPicker = false
                highlightedWordIndex = null
                viewModel.selectSurah(num)
            },
            onDismiss = { showSurahPicker = false }
        )
    }
}

@Composable
private fun StatMiniChip(
    label: String,
    value: String,
    bg: androidx.compose.ui.graphics.Color,
    fg: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = bg
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = fg
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg
            )
        }
    }
}
