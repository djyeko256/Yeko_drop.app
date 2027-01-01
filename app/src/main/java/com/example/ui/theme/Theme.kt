package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DropForgeDarkScheme = darkColorScheme(
    primary = CyanPulse,
    onPrimary = OnAccentDark,
    primaryContainer = CyanContainer,
    onPrimaryContainer = CyanPulse,
    secondary = AmberVu,
    onSecondary = OnAccentDark,
    secondaryContainer = AmberContainer,
    onSecondaryContainer = AmberBright,
    tertiary = MagentaDrop,
    onTertiary = TextPrimary,
    tertiaryContainer = MagentaContainer,
    onTertiaryContainer = MagentaDrop,
    background = BgObsidian,
    onBackground = TextPrimary,
    surface = SurfaceRack,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceCard,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = BgObsidian,
    surfaceContainerLow = SurfaceRack,
    surfaceContainer = SurfaceCard,
    surfaceContainerHigh = SurfaceElevated,
    surfaceContainerHighest = SurfaceHighest,
    outline = OutlineActive,
    outlineVariant = OutlineSubtle,
    error = CoralPeak,
    onError = OnAccentDark,
)

private val DropForgeShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun DropForgeTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = DropForgeDarkScheme,
        typography = DropForgeTypography,
        shapes = DropForgeShapes,
        content = content,
    )
}
