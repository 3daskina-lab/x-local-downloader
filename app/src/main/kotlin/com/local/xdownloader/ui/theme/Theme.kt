package com.local.xdownloader.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val OledBackground = Color(0xFF0B0E14)
val OledSurface = Color(0xFF151B26)
val OledSurfaceElevated = Color(0xFF1E2636)
val XBluePrimary = Color(0xFF1D9BF0)
val SecurityEmerald = Color(0xFF10B981)
val WarningAmber = Color(0xFFF59E0B)
val ErrorRose = Color(0xFFF43F5E)
val TextPrimary = Color(0xFFF1F5F9)
val TextSecondary = Color(0xFF94A3B8)
val OutlineSubtle = Color(0xFF283347)

private val XDarkColorScheme = darkColorScheme(
    primary = XBluePrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF0E3A5C),
    onPrimaryContainer = Color(0xFFD6EEFF),
    secondary = SecurityEmerald,
    onSecondary = Color(0xFF032116),
    secondaryContainer = Color(0xFF0A3327),
    onSecondaryContainer = Color(0xFFA7F3D0),
    background = OledBackground,
    onBackground = TextPrimary,
    surface = OledSurface,
    onSurface = TextPrimary,
    surfaceVariant = OledSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = OutlineSubtle,
    error = ErrorRose,
    onError = Color.White
)

private val XTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        color = TextPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        color = TextPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = TextPrimary
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = TextSecondary
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

@Composable
fun XLocalDLTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = XDarkColorScheme,
        typography = XTypography,
        content = content
    )
}
