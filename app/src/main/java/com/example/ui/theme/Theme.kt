package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val TurboDarkColorScheme =
  darkColorScheme(
    primary = ElectricCyan,
    onPrimary = OnCyan,
    primaryContainer = DeepCyanContainer,
    onPrimaryContainer = ElectricCyan,
    secondary = BlazeOrange,
    onSecondary = OnBlaze,
    secondaryContainer = DeepOrangeContainer,
    onSecondaryContainer = BlazeOrange,
    tertiary = EmeraldBoost,
    onTertiary = OnCyan,
    tertiaryContainer = EmeraldContainer,
    onTertiaryContainer = EmeraldBoost,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceElevated,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutline,
    error = CrimsonAlert,
    errorContainer = CrimsonContainer,
    onError = TextPrimary,
    onErrorContainer = CrimsonAlert,
  )

val TurboShapes =
  Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
  )

@Composable
fun TurboSpaceTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = TurboDarkColorScheme,
    typography = Typography,
    shapes = TurboShapes,
    content = content,
  )
}
