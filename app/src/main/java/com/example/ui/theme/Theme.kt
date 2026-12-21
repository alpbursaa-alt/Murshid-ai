package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val MurshidLightColorScheme = lightColorScheme(
    primary = EmeraldDeep,
    onPrimary = IvoryCard,
    primaryContainer = EmeraldMist,
    onPrimaryContainer = EmeraldForest,
    secondary = GoldDeep,
    onSecondary = IvoryCard,
    secondaryContainer = GoldSoft,
    onSecondaryContainer = InkCharcoal,
    tertiary = EmeraldSoft,
    onTertiary = IvoryCard,
    tertiaryContainer = EmeraldMist,
    onTertiaryContainer = EmeraldDeep,
    background = IvoryCanvas,
    onBackground = InkCharcoal,
    surface = IvoryCanvas,
    onSurface = InkCharcoal,
    surfaceVariant = IvoryElevated,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = IvoryCard,
    surfaceContainerLow = Color(0xFFF9F6EF),
    surfaceContainer = IvoryElevated,
    surfaceContainerHigh = IvoryMuted,
    surfaceContainerHighest = Color(0xFFDDD4BE),
    outline = IvoryOutline,
    outlineVariant = IvoryMuted,
    error = ErrorCrimson,
    onError = IvoryCard,
    errorContainer = ErrorBgLight,
    onErrorContainer = ErrorCrimson
)

private val MurshidDarkColorScheme = darkColorScheme(
    primary = GoldAntique,
    onPrimary = EmeraldForest,
    primaryContainer = EmeraldMid,
    onPrimaryContainer = NightIvoryText,
    secondary = EmeraldMist,
    onSecondary = EmeraldForest,
    secondaryContainer = GoldSurfaceDark,
    onSecondaryContainer = GoldSoft,
    tertiary = EmeraldSoft,
    onTertiary = NightIvoryText,
    tertiaryContainer = EmeraldTintDark,
    onTertiaryContainer = EmeraldMist,
    background = NightForestBg,
    onBackground = NightIvoryText,
    surface = NightForestSurface,
    onSurface = NightIvoryText,
    surfaceVariant = NightForestElevated,
    onSurfaceVariant = NightSecondaryText,
    surfaceContainerLowest = Color(0xFF06150F),
    surfaceContainerLow = NightForestSurface,
    surfaceContainer = NightForestCard,
    surfaceContainerHigh = NightForestElevated,
    surfaceContainerHighest = Color(0xFF1F4738),
    outline = NightOutline,
    outlineVariant = NightForestElevated,
    error = Color(0xFFE07A74),
    onError = NightForestBg,
    errorContainer = ErrorBgDark,
    onErrorContainer = Color(0xFFF6C8C5)
)

data class MurshidExtendedColors(
    val goldAccent: Color,
    val goldSubtleBg: Color,
    val statusActiveText: Color,
    val statusActiveBg: Color,
    val statusPlannedText: Color,
    val statusPlannedBg: Color,
    val statusInfraText: Color,
    val statusInfraBg: Color,
    val isDark: Boolean
)

val LocalMurshidColors = staticCompositionLocalOf {
    MurshidExtendedColors(
        goldAccent = GoldDeep,
        goldSubtleBg = GoldSoft,
        statusActiveText = StatusActiveGreen,
        statusActiveBg = StatusActiveBgLight,
        statusPlannedText = StatusPlannedAmber,
        statusPlannedBg = StatusPlannedBgLight,
        statusInfraText = StatusInfraSlate,
        statusInfraBg = StatusInfraBgLight,
        isDark = false
    )
}

object MurshidThemeTokens {
    val extended: MurshidExtendedColors
        @Composable get() = LocalMurshidColors.current
}

@Composable
fun MurshidTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) MurshidDarkColorScheme else MurshidLightColorScheme
    val extendedColors = if (darkTheme) {
        MurshidExtendedColors(
            goldAccent = GoldAntique,
            goldSubtleBg = GoldSurfaceDark,
            statusActiveText = Color(0xFF83CCA9),
            statusActiveBg = StatusActiveBgDark,
            statusPlannedText = Color(0xFFE5C47A),
            statusPlannedBg = StatusPlannedBgDark,
            statusInfraText = Color(0xFF9AC0D4),
            statusInfraBg = StatusInfraBgDark,
            isDark = true
        )
    } else {
        MurshidExtendedColors(
            goldAccent = GoldDeep,
            goldSubtleBg = GoldSoft,
            statusActiveText = StatusActiveGreen,
            statusActiveBg = StatusActiveBgLight,
            statusPlannedText = StatusPlannedAmber,
            statusPlannedBg = StatusPlannedBgLight,
            statusInfraText = StatusInfraSlate,
            statusInfraBg = StatusInfraBgLight,
            isDark = false
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
                WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalMurshidColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MurshidTypography,
            shapes = MurshidShapes,
            content = content
        )
    }
}
