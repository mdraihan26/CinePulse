package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ColorAlphaOutline = ObsidianOutline.copy(alpha = 0.6f)

private val CinePulseDarkScheme = darkColorScheme(
    primary = CinemaCoral,
    onPrimary = TextPrimary,
    primaryContainer = CinemaCoralSoft,
    onPrimaryContainer = CinemaCoral,
    secondary = AmberGold,
    onSecondary = ObsidianBg,
    secondaryContainer = AmberGoldSoft,
    onSecondaryContainer = AmberGold,
    tertiary = SkyBangla,
    onTertiary = ObsidianBg,
    tertiaryContainer = SkyBanglaSoft,
    onTertiaryContainer = SkyBangla,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianSurfaceContainer,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceContainer,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = ObsidianOutline,
    outline = ObsidianOutline,
    outlineVariant = ColorAlphaOutline,
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun CinePulseTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = CinePulseDarkScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
