package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.engine.AudioPlaybackState
import com.example.domain.model.Ayah
import com.example.ui.theme.MurshidThemeTokens
import com.example.ui.theme.quranArabicTextStyle

@Composable
fun QuranVerseCard(
    ayah: Ayah,
    arabicFontSizeSp: Float,
    showTranslation: Boolean,
    isBookmarked: Boolean,
    playbackState: AudioPlaybackState,
    onPlayClick: () -> Unit,
    onBookmarkClick: () -> Unit,
    modifier: Modifier = Modifier,
    isHighlighted: Boolean = false,
    hasAudioReference: Boolean = !ayah.audioUrl.isNullOrBlank(),
    onInspectWordsClick: (() -> Unit)? = null,
    trailingAction: (@Composable () -> Unit)? = null
) {
    val extended = MurshidThemeTokens.extended
    val isThisLoading = playbackState is AudioPlaybackState.Loading && playbackState.ayahGlobalNumber == ayah.globalNumber
    val isThisPlaying = playbackState is AudioPlaybackState.Playing && playbackState.ayahGlobalNumber == ayah.globalNumber

    val borderColor = when {
        isThisPlaying || isHighlighted -> extended.goldAccent
        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
    }
    val containerColor = when {
        isThisPlaying || isHighlighted -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f)
        else -> MaterialTheme.colorScheme.surfaceContainerLowest
    }

    val hizbPart = ayah.hizbNumber?.let { " • $it. Hizb" }.orEmpty()

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("ayah_card_${ayah.surahNumber}_${ayah.numberInSurah}"),
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        border = BorderStroke(if (isThisPlaying || isHighlighted) 1.2.dp else 0.75.dp, borderColor),
        tonalElevation = if (isThisPlaying) 2.dp else 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    RubElHizbBadge(
                        number = ayah.numberInSurah,
                        size = 38.dp
                    )
                    Text(
                        text = "${ayah.juzNumber}. Cüz$hizbPart • S. ${ayah.pageNumber}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (trailingAction != null) {
                        trailingAction()
                    }
                    if (onInspectWordsClick != null) {
                        IconButton(
                            onClick = onInspectWordsClick,
                            modifier = Modifier.testTag("inspect_ayah_${ayah.numberInSurah}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = "Kelime dizini ve tecvid açıklamaları",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    if (hasAudioReference) {
                        IconButton(
                            onClick = onPlayClick,
                            modifier = Modifier.testTag("play_ayah_${ayah.numberInSurah}")
                        ) {
                            when {
                                isThisLoading -> CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = extended.goldAccent
                                )
                                isThisPlaying -> Icon(
                                    imageVector = Icons.Filled.Pause,
                                    contentDescription = stringResource(R.string.cd_pause_audio),
                                    tint = extended.goldAccent,
                                    modifier = Modifier.size(22.dp)
                                )
                                else -> Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = stringResource(R.string.cd_play_audio),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = onBookmarkClick,
                        modifier = Modifier.testTag("bookmark_ayah_${ayah.numberInSurah}")
                    ) {
                        Icon(
                            imageVector = if (isBookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                            contentDescription = stringResource(R.string.cd_bookmark),
                            tint = if (isBookmarked) extended.goldAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Authentic Uthmani Arabic script rendered strictly RTL with Amiri Quran font
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Text(
                    text = ayah.textArabicUthmani,
                    style = quranArabicTextStyle(arabicFontSizeSp),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Right,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (showTranslation && ayah.translationTurkish.isNotBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                ManuscriptDivider()
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = ayah.translationTurkish,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Meâl: Türkiye Diyanet Vakfı (Ayet Bazlı)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                )
            }
        }
    }
}
