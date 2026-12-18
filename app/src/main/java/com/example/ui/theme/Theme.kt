package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val TacticalDarkColorScheme = darkColorScheme(
    primary = DroneCyan,
    onPrimary = ObsidianBg,
    primaryContainer = DroneCyanDim,
    onPrimaryContainer = TextPrimary,
    secondary = VacuumEmerald,
    onSecondary = ObsidianBg,
    secondaryContainer = VacuumEmeraldDim,
    onSecondaryContainer = TextPrimary,
    tertiary = CompanionViolet,
    onTertiary = ObsidianBg,
    tertiaryContainer = CompanionVioletDim,
    onTertiaryContainer = TextPrimary,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = SlateSurface,
    onSurface = TextPrimary,
    surfaceVariant = SlateSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = SlateBorder,
    error = HazardCrimson,
    onError = TextPrimary
)

val AeroShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AeroSweepTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = TacticalDarkColorScheme,
        typography = AeroTypography,
        shapes = AeroShapes,
        content = content
    )
}
