package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val AeroDarkColorScheme = darkColorScheme(
    primary = SkyCyan,
    onPrimary = CockpitAbyss,
    primaryContainer = SkyCyanDim,
    onPrimaryContainer = InstrumentWhite,
    secondary = StatusGreen,
    onSecondary = CockpitAbyss,
    secondaryContainer = StatusGreenBg,
    onSecondaryContainer = StatusGreen,
    tertiary = CautionAmber,
    onTertiary = CockpitAbyss,
    tertiaryContainer = CautionAmberBg,
    onTertiaryContainer = CautionAmber,
    error = CriticalRed,
    onError = InstrumentWhite,
    errorContainer = CriticalRedBg,
    onErrorContainer = CriticalRed,
    background = CockpitBackground,
    onBackground = InstrumentWhite,
    surface = CockpitSurface,
    onSurface = InstrumentWhite,
    surfaceVariant = CockpitSurfaceElevated,
    onSurfaceVariant = InstrumentMuted,
    outline = CockpitBorder
)

val AeroShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp)
)

@Composable
fun AeroWorldTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AeroDarkColorScheme,
        typography = AppTypography,
        shapes = AeroShapes,
        content = content
    )
}
