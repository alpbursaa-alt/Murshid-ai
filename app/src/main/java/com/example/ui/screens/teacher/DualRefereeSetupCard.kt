package com.example.ui.screens.teacher

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.engine.FastConformerModelManager
import com.example.data.engine.FastConformerModelState
import com.example.data.engine.WhisperModelManager
import com.example.data.engine.WhisperModelState
import com.example.ui.theme.MurshidThemeTokens

/**
 * Compact dual-model setup & status card for the offline Referee System:
 * - Primary fast tracker: Tilawi FastConformer (ONNX CTC, CC-BY-4.0, ~88 MB)
 * - Verification referee: Whisper Base Kur'an (ONNX INT8 seq2seq, Apache-2.0, ~106 MB)
 */
@Composable
fun DualRefereeSetupCard(
    fastState: FastConformerModelState,
    whisperState: WhisperModelState,
    onDownloadBoth: () -> Unit,
    onDownloadFast: () -> Unit,
    onCancelFast: () -> Unit,
    onDeleteFast: () -> Unit,
    onDownloadWhisper: () -> Unit,
    onCancelWhisper: () -> Unit,
    onDeleteWhisper: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = MurshidThemeTokens.extended
    val fastReady = fastState is FastConformerModelState.Ready
    val whisperReady = whisperState is WhisperModelState.Ready
    val bothReady = fastReady && whisperReady
    val anyDownloading = fastState is FastConformerModelState.Downloading || whisperState is WhisperModelState.Downloading
    var pendingDeleteModel by remember { mutableStateOf<String?>(null) }

    val cardBorder = when {
        bothReady -> extended.statusActiveText.copy(alpha = 0.35f)
        fastReady || whisperReady -> extended.goldAccent.copy(alpha = 0.45f)
        else -> extended.goldAccent.copy(alpha = 0.55f)
    }
    val cardBg = when {
        bothReady -> extended.statusActiveBg.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("dual_referee_setup_card"),
        shape = MaterialTheme.shapes.large,
        color = cardBg,
        border = BorderStroke(0.9.dp, cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (bothReady) extended.statusActiveBg else extended.goldSubtleBg
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.VerifiedUser,
                            contentDescription = null,
                            tint = if (bothReady) extended.statusActiveText else extended.goldAccent,
                            modifier = Modifier
                                .padding(7.dp)
                                .size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = when {
                                bothReady -> "Hakem Modu Aktif"
                                fastReady -> "Tek Model (Tilawi) Hazır"
                                whisperReady -> "Tek Model (Whisper) Hazır"
                                else -> "Çift Modelli Hakem Sistemi"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (bothReady) extended.statusActiveText else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = when {
                                bothReady -> "Tilawi + Whisper çevrimdışı birlikte doğruluyor"
                                fastReady || whisperReady -> "İkinci modeli ekleyerek yanlış uyarıları azaltın"
                                else -> "İkisi de ücretsiz, açık kaynak ve %100 çevrimdışı"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (bothReady) {
                                extended.statusActiveText.copy(alpha = 0.85f)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }

            // One-tap download both button when neither is downloaded
            if (!fastReady && !whisperReady && !anyDownloading) {
                Button(
                    onClick = onDownloadBoth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("download_both_models_button"),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Hakem İkilisini İndir (~194 MB)")
                }
            }

            // Model 1: Tilawi FastConformer
            ModelSlotRow(
                title = "Tilawi FastConformer • Hızlı Takip",
                subtitle = "${FastConformerModelManager.MODEL_ATTRIBUTION_TR} • ~${FastConformerModelManager.TOTAL_ESTIMATED_MB} MB",
                isChecking = fastState is FastConformerModelState.Checking,
                isReady = fastReady,
                readySizeMb = (fastState as? FastConformerModelState.Ready)?.totalSizeMb,
                downloading = (fastState as? FastConformerModelState.Downloading)?.let {
                    DownloadProgressInfo(it.progressFraction, it.downloadedBytes, it.totalBytes, it.currentFileLabelTr)
                },
                errorMessage = (fastState as? FastConformerModelState.Error)?.messageTr,
                isDiskSpaceError = (fastState as? FastConformerModelState.Error)?.isDiskSpaceError == true,
                downloadTestTag = "fastconformer_download_button",
                cancelTestTag = "fastconformer_cancel_button",
                deleteTestTag = "fastconformer_delete_button",
                onDownload = onDownloadFast,
                onCancel = onCancelFast,
                onDelete = { pendingDeleteModel = "fast" }
            )

            // Model 2: Whisper Base Kur'an
            ModelSlotRow(
                title = "Whisper Base Kur’an • Hakem Doğrulama",
                subtitle = "${WhisperModelManager.MODEL_ATTRIBUTION_TR} • ~${WhisperModelManager.TOTAL_ESTIMATED_MB} MB",
                isChecking = whisperState is WhisperModelState.Checking,
                isReady = whisperReady,
                readySizeMb = (whisperState as? WhisperModelState.Ready)?.totalSizeMb,
                downloading = (whisperState as? WhisperModelState.Downloading)?.let {
                    DownloadProgressInfo(it.progressFraction, it.downloadedBytes, it.totalBytes, it.currentFileLabelTr)
                },
                errorMessage = (whisperState as? WhisperModelState.Error)?.messageTr,
                isDiskSpaceError = (whisperState as? WhisperModelState.Error)?.isDiskSpaceError == true,
                downloadTestTag = "whisper_download_model_button",
                cancelTestTag = "whisper_cancel_download_button",
                deleteTestTag = "whisper_delete_model_button",
                onDownload = onDownloadWhisper,
                onCancel = onCancelWhisper,
                onDelete = { pendingDeleteModel = "whisper" }
            )
        }
    }

    pendingDeleteModel?.let { target ->
        val isFast = target == "fast"
        AlertDialog(
            onDismissRequest = { pendingDeleteModel = null },
            title = { Text(if (isFast) "Tilawi Modelini Sil" else "Whisper Modelini Sil") },
            text = {
                Text(
                    if (isFast) {
                        "Tilawi FastConformer (~88 MB) cihazdan silinecek. Whisper kuruluysa tek model modunda çalışmaya devam edebilirsiniz."
                    } else {
                        "Whisper Base Kur’an (~106 MB) cihazdan silinecek. Tilawi kuruluysa tek model modunda çalışmaya devam edebilirsiniz."
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteModel = null
                        if (isFast) onDeleteFast() else onDeleteWhisper()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Sil") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteModel = null }) { Text("Vazgeç") }
            }
        )
    }
}

private data class DownloadProgressInfo(
    val fraction: Float,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val labelTr: String
)

@Composable
private fun ModelSlotRow(
    title: String,
    subtitle: String,
    isChecking: Boolean,
    isReady: Boolean,
    readySizeMb: Int?,
    downloading: DownloadProgressInfo?,
    errorMessage: String?,
    isDiskSpaceError: Boolean,
    downloadTestTag: String,
    cancelTestTag: String,
    deleteTestTag: String,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    val extended = MurshidThemeTokens.extended
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(
            0.7.dp,
            when {
                errorMessage != null -> MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                isReady -> extended.statusActiveText.copy(alpha = 0.25f)
                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isReady && readySizeMb != null) "$subtitle • $readySizeMb MB kurulu" else subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                when {
                    isChecking -> {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(10.dp)
                                .size(18.dp),
                            strokeWidth = 2.dp
                        )
                    }
                    isReady -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = "Hazır",
                                tint = extended.statusActiveText,
                                modifier = Modifier.size(18.dp)
                            )
                            IconButton(
                                onClick = onDelete,
                                modifier = Modifier.testTag(deleteTestTag)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Modeli sil",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                    downloading != null -> {
                        IconButton(
                            onClick = onCancel,
                            modifier = Modifier.testTag(cancelTestTag)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "İndirmeyi iptal et",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    else -> {
                        OutlinedButton(
                            onClick = onDownload,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag(downloadTestTag)
                        ) {
                            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("İndir")
                        }
                    }
                }
            }

            if (downloading != null) {
                val animatedProgress by animateFloatAsState(
                    targetValue = downloading.fraction,
                    animationSpec = tween(180),
                    label = "model_slot_progress"
                )
                val doneMb = downloading.downloadedBytes / (1024.0 * 1024.0)
                val totalMb = (downloading.totalBytes / (1024.0 * 1024.0)).coerceAtLeast(1.0)
                val pct = (downloading.fraction * 100f).toInt().coerceIn(0, 100)
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
                Text(
                    text = String.format("%% %d • %.1f / %.0f MB • %s", pct, doneMb, totalMb, downloading.labelTr),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (errorMessage != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f)
                    )
                    AnimatedVisibility(visible = !isDiskSpaceError) {
                        IconButton(onClick = onDownload) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = "Tekrar dene",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
