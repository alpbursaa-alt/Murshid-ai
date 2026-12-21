package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.ui.theme.MurshidThemeTokens

/**
 * Genuine live PCM microphone level waveform visualizer driven solely by captured audio RMS values.
 */
@Composable
fun LiveAudioWaveform(
    levels: List<Float>,
    isActive: Boolean,
    modifier: Modifier = Modifier,
    activeColor: Color = MurshidThemeTokens.extended.goldAccent,
    inactiveColor: Color = MaterialTheme.colorScheme.outline
) {
    val barColor = if (isActive) activeColor else inactiveColor.copy(alpha = 0.55f)
    val animatedScale = animateFloatAsState(
        targetValue = if (isActive) 1f else 0.25f,
        animationSpec = tween(220),
        label = "waveform_scale"
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
    ) {
        if (levels.isEmpty()) return@Canvas
        val barCount = levels.size
        val spacing = 4.dp.toPx()
        val totalSpacing = spacing * (barCount - 1)
        val barWidth = ((size.width - totalSpacing) / barCount).coerceAtLeast(3f)
        val maxBarHeight = size.height * 0.88f
        val minBarHeight = 4.dp.toPx()

        levels.forEachIndexed { index, rawLevel ->
            val level = rawLevel.coerceIn(0.04f, 1f) * animatedScale.value
            val barHeight = (maxBarHeight * level).coerceAtLeast(minBarHeight)
            val x = index * (barWidth + spacing)
            val y = (size.height - barHeight) / 2f
            drawRoundRect(
                color = barColor.copy(alpha = (0.45f + level * 0.55f).coerceIn(0.35f, 1f)),
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}
