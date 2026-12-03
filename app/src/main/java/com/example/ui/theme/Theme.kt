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
    primary = Color(0xFF5CE1FF),
    onPrimary = Color(0xFF003544),
    primaryContainer = Color(0xFF004D61),
    onPrimaryContainer = Color(0xFFB8EAFF),
    inversePrimary = OpticalCyanDark,
    secondary = Color(0xFFFFC145),
    onSecondary = Color(0xFF3F2E00),
    secondaryContainer = Color(0xFF5A4300),
    onSecondaryContainer = Color(0xFFFFDF9B),
    tertiary = Color(0xFF4ADE80),
    onTertiary = Color(0xFF00391B),
    tertiaryContainer = Color(0xFF00522A),
    onTertiaryContainer = Color(0xFFA7F3D0),
    error = Color(0xFFFF5C70),
    onError = Color(0xFF5F0014),
    errorContainer = Color(0xFF7A001E),
    onErrorContainer = Color(0xFFFFD9DE),
    background = ObsidianBg,
    onBackground = TextOnDarkPrimary,
    surface = ObsidianSurface,
    onSurface = TextOnDarkPrimary,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = TextOnDarkSecondary,
    surfaceTint = Color(0xFF5CE1FF),
    surfaceContainerLowest = ObsidianSurfaceLowest,
    surfaceContainerLow = ObsidianSurfaceLow,
    surfaceContainer = ObsidianSurfaceContainer,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = ObsidianSurfaceHighest,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineVariant,
    inverseSurface = Color(0xFFE8EEF7),
    inverseOnSurface = Color(0xFF101828),
    scrim = Color(0xFF040812)
)

private val DayGlareColorScheme = lightColorScheme(
    primary = OpticalCyanDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC8E9FF),
    onPrimaryContainer = Color(0xFF001E2D),
    inversePrimary = Color(0xFF7AD8FF),
    secondary = SignalAmberDark,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE5B8),
    onSecondaryContainer = Color(0xFF331B00),
    tertiary = FiberEmeraldDark,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFC2F5DC),
    onTertiaryContainer = Color(0xFF002114),
    error = AlertCrimsonDark,
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD9),
    onErrorContainer = Color(0xFF410008),
    background = DaylightBg,
    onBackground = TextOnLightPrimary,
    surface = DaylightSurface,
    onSurface = TextOnLightPrimary,
    surfaceVariant = DaylightSurfaceContainer,
    onSurfaceVariant = TextOnLightSecondary,
    surfaceTint = OpticalCyanDark,
    surfaceContainerLowest = DaylightSurfaceLowest,
    surfaceContainerLow = DaylightSurfaceLow,
    surfaceContainer = DaylightSurfaceContainer,
    surfaceContainerHigh = DaylightSurfaceHigh,
    surfaceContainerHighest = DaylightSurfaceHighest,
    outline = DaylightOutline,
    outlineVariant = DaylightOutlineVariant,
    inverseSurface = Color(0xFF182237),
    inverseOnSurface = Color(0xFFF4F7FC),
    scrim = Color(0xFF000000)
)

val FiberTraceShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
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
