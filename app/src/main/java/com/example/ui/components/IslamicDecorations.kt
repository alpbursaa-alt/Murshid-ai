package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.MurshidThemeTokens

/**
 * Minimal Rub el Hizb geometric octagonal star badge for surah/ayah numbering.
 */
@Composable
fun RubElHizbBadge(
    number: Int,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    strokeColor: Color = MurshidThemeTokens.extended.goldAccent,
    fillColor: Color = Color.Transparent,
    textColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val side = this.size.minDimension * 0.64f
            val topLeft = Offset(
                (this.size.width - side) / 2f,
                (this.size.height - side) / 2f
            )
            val strokeWidth = 1.4.dp.toPx()
            if (fillColor != Color.Transparent) {
                drawRect(color = fillColor, topLeft = topLeft, size = Size(side, side))
                rotate(45f) {
                    drawRect(color = fillColor, topLeft = topLeft, size = Size(side, side))
                }
            }
            drawRect(
                color = strokeColor,
                topLeft = topLeft,
                size = Size(side, side),
                style = Stroke(width = strokeWidth)
            )
            rotate(45f) {
                drawRect(
                    color = strokeColor,
                    topLeft = topLeft,
                    size = Size(side, side),
                    style = Stroke(width = strokeWidth)
                )
            }
        }
        Text(
            text = number.toString(),
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = if (number >= 100) 10.sp else 11.sp
            ),
            color = textColor,
            maxLines = 1
        )
    }
}

/**
 * Restrained antique-gold hairline divider with centered diamond ornament.
 */
@Composable
fun ManuscriptDivider(
    modifier: Modifier = Modifier,
    color: Color = MurshidThemeTokens.extended.goldAccent.copy(alpha = 0.4f)
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            thickness = 0.75.dp,
            color = color
        )
        Canvas(modifier = Modifier.size(16.dp)) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val r = 3.2.dp.toPx()
            val path = Path().apply {
                moveTo(cx, cy - r)
                lineTo(cx + r, cy)
                lineTo(cx, cy + r)
                lineTo(cx - r, cy)
                close()
            }
            drawPath(path = path, color = color)
        }
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            thickness = 0.75.dp,
            color = color
        )
    }
}
