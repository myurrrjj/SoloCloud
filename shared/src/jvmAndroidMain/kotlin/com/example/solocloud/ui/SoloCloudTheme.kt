package com.example.solocloud.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object SoloColors {
    // Material 3 Expressive Tonal Surface Hierarchy (no harsh neon borders)
    val Background = Color(0xFF111318)
    val SurfaceLowest = Color(0xFF0C0E13)
    val SurfaceLow = Color(0xFF191C22)
    val Surface = Color(0xFF1E222A)
    val SurfaceHigh = Color(0xFF282D37)
    val SurfaceHighest = Color(0xFF333946)

    // Expressive Accent Trio: Periwinkle Primary, Sage Secondary, Apricot Tertiary
    val Primary = Color(0xFFB5C4FF)
    val OnPrimary = Color(0xFF0E2359)
    val PrimaryContainer = Color(0xFF2B3E78)
    val OnPrimaryContainer = Color(0xFFDCE2FF)

    val Secondary = Color(0xFFA6D6B8)
    val OnSecondary = Color(0xFF0C3823)
    val SecondaryContainer = Color(0xFF224D37)
    val OnSecondaryContainer = Color(0xFFC6F3D6)

    val Tertiary = Color(0xFFFFB599)
    val OnTertiary = Color(0xFF551F0B)
    val TertiaryContainer = Color(0xFF72341D)
    val OnTertiaryContainer = Color(0xFFFFDBCE)

    val Error = Color(0xFFFFB4AB)
    val OnError = Color(0xFF690005)
    val ErrorContainer = Color(0xFF63222A)
    val OnErrorContainer = Color(0xFFFFDAD6)

    val TextPrimary = Color(0xFFE6E1E8)
    val TextSecondary = Color(0xFFB5B2BF)
    val TextMuted = Color(0xFF838190)
    val OutlineVariant = Color(0xFF434754)
}

private val SoloExpressiveDarkScheme = darkColorScheme(
    primary = SoloColors.Primary,
    onPrimary = SoloColors.OnPrimary,
    primaryContainer = SoloColors.PrimaryContainer,
    onPrimaryContainer = SoloColors.OnPrimaryContainer,
    secondary = SoloColors.Secondary,
    onSecondary = SoloColors.OnSecondary,
    secondaryContainer = SoloColors.SecondaryContainer,
    onSecondaryContainer = SoloColors.OnSecondaryContainer,
    tertiary = SoloColors.Tertiary,
    onTertiary = SoloColors.OnTertiary,
    tertiaryContainer = SoloColors.TertiaryContainer,
    onTertiaryContainer = SoloColors.OnTertiaryContainer,
    background = SoloColors.Background,
    onBackground = SoloColors.TextPrimary,
    surface = SoloColors.Surface,
    onSurface = SoloColors.TextPrimary,
    surfaceVariant = SoloColors.SurfaceHigh,
    onSurfaceVariant = SoloColors.TextSecondary,
    error = SoloColors.Error,
    onError = SoloColors.OnError,
    errorContainer = SoloColors.ErrorContainer,
    onErrorContainer = SoloColors.OnErrorContainer,
    outlineVariant = SoloColors.OutlineVariant
)

private val SoloExpressiveTypography = Typography(
    displaySmall = TextStyle(
        fontWeight = FontWeight.Black,
        fontSize = 32.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.8).sp
    ),
    headlineSmall = TextStyle(
        fontWeight = FontWeight.ExtraBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.4).sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.1).sp
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.6.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

@Composable
fun SoloCloudTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SoloExpressiveDarkScheme,
        typography = SoloExpressiveTypography,
        content = content
    )
}
