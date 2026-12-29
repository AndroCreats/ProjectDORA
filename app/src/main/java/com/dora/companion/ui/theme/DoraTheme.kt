package com.dora.companion.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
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

// Original DORA futuristic blue-and-white color identity
val DoraBluePrimary = Color(0xFF1976D2)
val DoraSkyCyan = Color(0xFF38B6FF)
val DoraSoftAqua = Color(0xFFE3F2FD)
val DoraDeepNavy = Color(0xFF0A192F)
val DoraNavyCard = Color(0xFF112642)
val DoraIceBg = Color(0xFFF4F8FE)
val DoraAlertCoral = Color(0xFFE53935)
val DoraSuccessTeal = Color(0xFF00897B)
val DoraAmber = Color(0xFFF9A825)

private val DoraLightColors = lightColorScheme(
    primary = DoraBluePrimary,
    onPrimary = Color.White,
    primaryContainer = DoraSoftAqua,
    onPrimaryContainer = Color(0xFF0B3C6D),
    secondary = Color(0xFF0288D1),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE1F5FE),
    onSecondaryContainer = Color(0xFF014361),
    tertiary = DoraSuccessTeal,
    background = DoraIceBg,
    onBackground = Color(0xFF0E1B2E),
    surface = Color.White,
    onSurface = Color(0xFF0E1B2E),
    surfaceVariant = Color(0xFFE8F0FA),
    onSurfaceVariant = Color(0xFF43566E),
    error = DoraAlertCoral,
    outline = Color(0xFFC5D7EB)
)

private val DoraDarkColors = darkColorScheme(
    primary = DoraSkyCyan,
    onPrimary = Color(0xFF00233F),
    primaryContainer = Color(0xFF0D3B66),
    onPrimaryContainer = Color(0xFFD6EEFF),
    secondary = Color(0xFF64B5F6),
    onSecondary = Color(0xFF002242),
    secondaryContainer = Color(0xFF133859),
    onSecondaryContainer = Color(0xFFCBE8FF),
    tertiary = Color(0xFF4DB6AC),
    background = DoraDeepNavy,
    onBackground = Color(0xFFEAF3FF),
    surface = DoraNavyCard,
    onSurface = Color(0xFFEAF3FF),
    surfaceVariant = Color(0xFF193252),
    onSurfaceVariant = Color(0xFFA8C2DF),
    error = Color(0xFFFF6B6B),
    outline = Color(0xFF28466B)
)

private val DoraTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

@Composable
fun DoraTheme(
    darkThemePreference: String = "SYSTEM",
    content: @Composable () -> Unit
) {
    val useDark = when (darkThemePreference.uppercase()) {
        "DARK" -> true
        "LIGHT" -> false
        else -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (useDark) DoraDarkColors else DoraLightColors,
        typography = DoraTypography,
        content = content
    )
}
