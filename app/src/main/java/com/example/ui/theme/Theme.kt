package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

private val AudioStudioDarkColorScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = TextPrimary,
    primaryContainer = ElectricBlueMuted,
    onPrimaryContainer = ElectricBlueBright,
    secondary = ElectricBlueBright,
    onSecondary = TextPrimary,
    background = StudioBackground,
    onBackground = TextPrimary,
    surface = StudioSurface,
    onSurface = TextPrimary,
    surfaceVariant = StudioCard,
    onSurfaceVariant = TextSecondary,
    outline = StudioCardBorder,
    error = StudioDanger,
    onError = TextPrimary
)

private val AudioStudioShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun AudioStudioTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AudioStudioDarkColorScheme,
        typography = StudioTypography,
        shapes = AudioStudioShapes,
        content = content
    )
}
