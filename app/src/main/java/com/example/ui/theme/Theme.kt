package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val NightOutageColorScheme = darkColorScheme(
    primary = OpticalCyan,
    onPrimary = ObsidianBg,
    primaryContainer = Color(0xFF003642),
    onPrimaryContainer = OpticalCyan,
    secondary = SignalAmber,
    onSecondary = ObsidianBg,
    secondaryContainer = Color(0xFF3E2A00),
    onSecondaryContainer = SignalAmber,
    tertiary = FiberEmerald,
    onTertiary = ObsidianBg,
    error = AlertCrimson,
    onError = Color.White,
    background = ObsidianBg,
    onBackground = TextOnDarkPrimary,
    surface = ObsidianSurface,
    onSurface = TextOnDarkPrimary,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = TextOnDarkSecondary,
    outline = ObsidianBorder,
    inverseSurface = Color(0xFFF1F5F9),
    inverseOnSurface = Color(0xFF0F172A)
)

private val DayGlareColorScheme = lightColorScheme(
    primary = OpticalCyanDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0F2FE),
    onPrimaryContainer = Color(0xFF075985),
    secondary = SignalAmberDark,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFEF3C7),
    onSecondaryContainer = Color(0xFF92400E),
    tertiary = FiberEmeraldDark,
    onTertiary = Color.White,
    error = AlertCrimsonDark,
    onError = Color.White,
    background = DaylightBg,
    onBackground = TextOnLightPrimary,
    surface = DaylightSurface,
    onSurface = TextOnLightPrimary,
    surfaceVariant = DaylightSurfaceHigh,
    onSurfaceVariant = TextOnLightSecondary,
    outline = DaylightBorder,
    inverseSurface = Color(0xFF0F172A),
    inverseOnSurface = Color(0xFFF8FAFC)
)

val FiberTraceShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun FiberTraceTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) NightOutageColorScheme else DayGlareColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = FiberTraceShapes
    ) {
        CompositionLocalProvider(LocalContentColor provides colorScheme.onSurface) {
            content()
        }
    }
}
