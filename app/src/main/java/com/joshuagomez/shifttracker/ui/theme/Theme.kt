package com.joshuagomez.shifttracker.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle

object ShiftPalette {
    val BgTop = Color(0xFF102A5C)
    val BgBottom = Color(0xFF050914)
    val CardSurface = Color(0xCC0D172B)
    val CardSurfaceElevated = Color(0xE613213D)
    val CardBorder = Color(0x2E7CB8FF)
    val AccentBlue = Color(0xFF3B82F6)
    val AccentCyan = Color(0xFF60A5FA)
    val AccentGlow = Color(0x4D3B82F6)
    val UnpaidRed = Color(0xFFFF5A5F)
    val WarningAmber = Color(0xFFF59E0B)
    val TextPrimary = Color(0xFFF3F6FC)
    val TextMuted = Color(0xFF94A3B8)

    val ScreenBackgroundBrush = Brush.verticalGradient(
        colors = listOf(BgTop, BgBottom)
    )
    val BarGradientBrush = Brush.verticalGradient(
        colors = listOf(AccentCyan, AccentBlue, Color(0xFF1D4ED8))
    )
    val PrimaryActionBrush = Brush.horizontalGradient(
        colors = listOf(AccentCyan, AccentBlue)
    )
}

val NavyPrimary = Color(0xFF1E3A5F)
val NavyDarkSurface = ShiftPalette.BgBottom
val NavyCardDark = ShiftPalette.CardSurface
val NavyElevatedDark = ShiftPalette.CardSurfaceElevated
val GrayMutedDark = ShiftPalette.TextMuted
val WhitePure = Color(0xFFFFFFFF)
val GrayLightBg = Color(0xFFF1F5F9)
val GrayCardLight = Color(0xFFFFFFFF)
val GrayBorderLight = Color(0xFFCBD5E1)
val ClockInGreen = ShiftPalette.AccentBlue
val ClockOutRed = ShiftPalette.UnpaidRed

val TabularAmountStyle = TextStyle(
    fontFeatureSettings = "tnum"
)

private val DarkColorScheme = darkColorScheme(
    primary = ShiftPalette.AccentBlue,
    onPrimary = WhitePure,
    primaryContainer = ShiftPalette.CardSurfaceElevated,
    onPrimaryContainer = ShiftPalette.TextPrimary,
    secondary = ShiftPalette.AccentCyan,
    onSecondary = ShiftPalette.BgBottom,
    background = ShiftPalette.BgBottom,
    onBackground = ShiftPalette.TextPrimary,
    surface = ShiftPalette.CardSurface,
    onSurface = ShiftPalette.TextPrimary,
    surfaceVariant = ShiftPalette.CardSurfaceElevated,
    onSurfaceVariant = ShiftPalette.TextMuted,
    outline = ShiftPalette.CardBorder,
    error = ShiftPalette.UnpaidRed,
    onError = WhitePure
)

private val LightColorScheme = lightColorScheme(
    primary = NavyPrimary,
    onPrimary = WhitePure,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = NavyPrimary,
    secondary = Color(0xFF475569),
    onSecondary = WhitePure,
    background = GrayLightBg,
    onBackground = Color(0xFF0F172A),
    surface = GrayCardLight,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE2E8F0),
    onSurfaceVariant = Color(0xFF475569),
    outline = GrayBorderLight,
    error = ShiftPalette.UnpaidRed,
    onError = WhitePure
)

@Composable
fun ShiftTrackerTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography(),
        content = content
    )
}
