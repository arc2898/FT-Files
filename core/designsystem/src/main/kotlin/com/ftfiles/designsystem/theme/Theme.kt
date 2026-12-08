package com.ftfiles.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

enum class FtThemeMode { SYSTEM, LIGHT, DARK }

/**
 * Curated accent presets. Each is a hand-tuned light/dark pair chosen for
 * contrast on the FT-Files neutral surfaces — not a generated tint ramp.
 */
enum class FtAccent(
    val label: String,
    val lightPrimary: Color,
    val darkPrimary: Color,
) {
    PORCELAIN("Porcelain", Color(0xFF2F6FED), Color(0xFF7AA8FF)),
    SAGE("Sage", Color(0xFF2E7D52), Color(0xFF7FCB9B)),
    AMBER("Amber", Color(0xFFB4690E), Color(0xFFFFB35C)),
    VIOLET("Violet", Color(0xFF6D4AC8), Color(0xFFB79CFF)),
    ROSE("Rose", Color(0xFFC93A5E), Color(0xFFFF8FA3)),
}

private fun lightScheme(accent: FtAccent): ColorScheme = lightColorScheme(
    primary = accent.lightPrimary,
    onPrimary = Color.White,
    primaryContainer = accent.lightPrimary.copy(alpha = 0.14f),
    onPrimaryContainer = Color(0xFF1C1C1E),
    secondary = Color(0xFF636366),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE8E8EE),
    onSecondaryContainer = Color(0xFF1C1C1E),
    background = Color(0xFFF5F5F7),
    onBackground = Color(0xFF1C1C1E),
    surface = Color.White,
    onSurface = Color(0xFF1C1C1E),
    surfaceVariant = Color(0xFFECECF1),
    onSurfaceVariant = Color(0xFF636366),
    outline = Color(0xFFC7C7CE),
    outlineVariant = Color(0xFFE3E3EA),
    error = Color(0xFFC1272D),
    errorContainer = Color(0xFFFBE3E4),
    scrim = Color(0xFF1C1C1E),
)

private fun darkScheme(accent: FtAccent): ColorScheme = darkColorScheme(
    primary = accent.darkPrimary,
    onPrimary = Color(0xFF0B0B0F),
    primaryContainer = accent.darkPrimary.copy(alpha = 0.22f),
    onPrimaryContainer = Color(0xFFF2F2F7),
    secondary = Color(0xFFAEAEB2),
    onSecondary = Color(0xFF0B0B0F),
    secondaryContainer = Color(0xFF2C2C2E),
    onSecondaryContainer = Color(0xFFF2F2F7),
    background = Color(0xFF0A0A0C),
    onBackground = Color(0xFFF2F2F7),
    surface = Color(0xFF1C1C21),
    onSurface = Color(0xFFF2F2F7),
    surfaceVariant = Color(0xFF2C2C30),
    onSurfaceVariant = Color(0xFFAEAEB2),
    outline = Color(0xFF48484C),
    outlineVariant = Color(0xFF333338),
    error = Color(0xFFFF6B62),
    errorContainer = Color(0xFF4A2222),
    scrim = Color.Black,
)

/** FT-Files type scale: iOS-like hierarchy on the system typeface (no bundled proprietary fonts). */
val FtTypography = Typography(
    displaySmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.4).sp),
    headlineLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.3).sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.2).sp),
    headlineSmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 21.sp, lineHeight = 27.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, lineHeight = 25.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 17.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 17.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp),
)

@Composable
fun FtTheme(
    mode: FtThemeMode = FtThemeMode.SYSTEM,
    accent: FtAccent = FtAccent.PORCELAIN,
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        FtThemeMode.SYSTEM -> isSystemInDarkTheme()
        FtThemeMode.LIGHT -> false
        FtThemeMode.DARK -> true
    }
    MaterialTheme(
        colorScheme = if (dark) darkScheme(accent) else lightScheme(accent),
        typography = FtTypography,
        content = content,
    )
}

@Composable
fun ftIsDark(mode: FtThemeMode = FtThemeMode.SYSTEM): Boolean = when (mode) {
    FtThemeMode.SYSTEM -> isSystemInDarkTheme()
    FtThemeMode.LIGHT -> false
    FtThemeMode.DARK -> true
}
