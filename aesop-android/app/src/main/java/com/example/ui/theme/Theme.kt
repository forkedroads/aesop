package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val WarmLightColorScheme = lightColorScheme(
    primary = WarmAmber,
    onPrimary = Color.White,
    primaryContainer = WarmAmberSoft,
    onPrimaryContainer = WarmAmberText,
    secondary = TwilightIndigo,
    onSecondary = Color.White,
    secondaryContainer = TwilightIndigoSoft,
    onSecondaryContainer = TwilightIndigo,
    tertiary = SageGreen,
    onTertiary = Color.White,
    tertiaryContainer = SageGreenSoft,
    onTertiaryContainer = SageGreen,
    background = WarmCream,
    onBackground = EspressoInk,
    surface = WarmCream,
    onSurface = EspressoInk,
    surfaceVariant = WarmSurfaceLow,
    onSurfaceVariant = CocoaInk,
    surfaceContainerLowest = WarmSurfaceCard,
    surfaceContainerLow = WarmSurfaceLow,
    surfaceContainer = WarmSurfaceLow,
    surfaceContainerHigh = WarmSurfaceHigh,
    outline = WarmOutline,
    outlineVariant = WarmOutline,
    error = CoralError,
    onError = Color.White,
    errorContainer = CoralErrorSoft,
    onErrorContainer = CoralError
)

private val BedtimeDarkColorScheme = darkColorScheme(
    primary = BedtimeAmber,
    onPrimary = EspressoInk,
    primaryContainer = BedtimeAmberSoft,
    onPrimaryContainer = BedtimeCreamText,
    secondary = TwilightIndigoSoft,
    onSecondary = TwilightIndigo,
    secondaryContainer = BedtimeNightHigh,
    onSecondaryContainer = BedtimeCreamText,
    tertiary = SageGreenSoft,
    onTertiary = SageGreen,
    tertiaryContainer = BedtimeNightHigh,
    onTertiaryContainer = SageGreenSoft,
    background = BedtimeNight,
    onBackground = BedtimeCreamText,
    surface = BedtimeNight,
    onSurface = BedtimeCreamText,
    surfaceVariant = BedtimeNightCard,
    onSurfaceVariant = BedtimeMutedText,
    surfaceContainerLowest = BedtimeNightCard,
    surfaceContainerLow = BedtimeNightCard,
    surfaceContainer = BedtimeNightCard,
    surfaceContainerHigh = BedtimeNightHigh,
    outline = BedtimeOutline,
    outlineVariant = BedtimeOutline,
    error = CoralErrorSoft,
    onError = CoralError,
    errorContainer = Color(0xFF5C1515),
    onErrorContainer = CoralErrorSoft
)

val PhotoStoryShapes = Shapes(
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(24.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun PhotoStoryTheme(
    bedtimeDarkMode: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (bedtimeDarkMode) BedtimeDarkColorScheme else WarmLightColorScheme,
        typography = PhotoStoryTypography,
        shapes = PhotoStoryShapes,
        content = content
    )
}
