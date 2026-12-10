package com.example.solocloud.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object SoloColors {
    val Background = Color(0xFF0B0F1A)
    val Surface = Color(0xFF131A2B)
    val SurfaceElevated = Color(0xFF1B243B)
    val Border = Color(0xFF283556)
    val Cyan = Color(0xFF38BDF8)
    val Violet = Color(0xFFA78BFA)
    val Emerald = Color(0xFF34D399)
    val Coral = Color(0xFFFB7185)
    val Amber = Color(0xFFFBBF24)
    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFF94A3B8)
}

private val SoloDarkScheme = darkColorScheme(
    primary = SoloColors.Cyan,
    onPrimary = Color(0xFF06131F),
    secondary = SoloColors.Violet,
    onSecondary = Color(0xFF140A2B),
    tertiary = SoloColors.Emerald,
    background = SoloColors.Background,
    onBackground = SoloColors.TextPrimary,
    surface = SoloColors.Surface,
    onSurface = SoloColors.TextPrimary,
    surfaceVariant = SoloColors.SurfaceElevated,
    onSurfaceVariant = SoloColors.TextSecondary,
    error = SoloColors.Coral,
    outline = SoloColors.Border
)

@Composable
fun SoloCloudTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SoloDarkScheme,
        content = content
    )
}
