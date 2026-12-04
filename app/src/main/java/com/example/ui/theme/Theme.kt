package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val StratumDarkColorScheme = darkColorScheme(
    primary = AmberPrimary,
    onPrimary = ObsidianBg,
    primaryContainer = AmberSoft,
    onPrimaryContainer = AmberBright,
    secondary = CyanTelemetry,
    onSecondary = ObsidianBg,
    secondaryContainer = CyanSoft,
    onSecondaryContainer = CyanTelemetry,
    tertiary = EmeraldValid,
    onTertiary = ObsidianBg,
    tertiaryContainer = EmeraldSoft,
    onTertiaryContainer = EmeraldValid,
    error = CoralAlert,
    onError = ObsidianBg,
    errorContainer = CoralSoft,
    onErrorContainer = CoralAlert,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = BorderSubtle,
    outlineVariant = SurfaceHighlight
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun StratumPulseTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = StratumDarkColorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
