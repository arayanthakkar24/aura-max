package com.aura.assistant.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object AuraColors {
    val Obsidian = Color(0xFF050A14)
    val Midnight = Color(0xFF0A1628)
    val SurfaceGlass = Color(0xB80E1E38)
    val SurfaceGlassStrong = Color(0xDC0C1B33)
    val GlassBorder = Color(0x5529A9FF)
    val GlassBorderSubtle = Color(0x2E5BC8FF)
    val ElectricBlue = Color(0xFF29A9FF)
    val CyanGlow = Color(0xFF00E5FF)
    val IndigoAccent = Color(0xFF3E6BFF)
    val IceText = Color(0xFFEAF7FF)
    val MutedText = Color(0xFF93B3CC)
    val Success = Color(0xFF34D399)
    val Warning = Color(0xFFFBBF24)
    val Error = Color(0xFFFF6B7A)
}

private val AuraColorScheme = darkColorScheme(
    primary = AuraColors.ElectricBlue,
    onPrimary = AuraColors.Obsidian,
    secondary = AuraColors.CyanGlow,
    onSecondary = AuraColors.Obsidian,
    tertiary = AuraColors.IndigoAccent,
    background = AuraColors.Obsidian,
    onBackground = AuraColors.IceText,
    surface = AuraColors.Midnight,
    onSurface = AuraColors.IceText,
    surfaceVariant = AuraColors.SurfaceGlass,
    onSurfaceVariant = AuraColors.MutedText,
    error = AuraColors.Error,
)

private val AuraTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        letterSpacing = 0.4.sp,
        color = AuraColors.IceText,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        letterSpacing = 0.2.sp,
        color = AuraColors.IceText,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = AuraColors.IceText,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 0.5.sp,
        color = AuraColors.MutedText,
    ),
)

@Composable
fun AuraTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AuraColorScheme,
        typography = AuraTypography,
        content = content,
    )
}
