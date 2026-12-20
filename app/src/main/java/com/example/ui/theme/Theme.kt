package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ColorElevated = androidx.compose.ui.graphics.Color(0xFF2B3347)

private val CodeFrameDarkColorScheme = darkColorScheme(
    primary = CyanMintPrimary,
    onPrimary = OnCyanMint,
    primaryContainer = CyanMintContainer,
    onPrimaryContainer = CyanMintPrimary,
    secondary = IrisSecondary,
    onSecondary = OnIris,
    secondaryContainer = IrisContainer,
    onSecondaryContainer = IrisSecondary,
    tertiary = AmberTertiary,
    onTertiary = OnAmber,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = AmberTertiary,
    error = CoralError,
    onError = OnCoral,
    errorContainer = CoralContainer,
    onErrorContainer = CoralError,
    background = ObsidianBackground,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = CodeBackground,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceVariant,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    surfaceContainerHighest = ColorElevated,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineSubtle
)

val CodeFrameShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun CodeFrameTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = CodeFrameDarkColorScheme,
        typography = CodeFrameTypography,
        shapes = CodeFrameShapes,
        content = content
    )
}
