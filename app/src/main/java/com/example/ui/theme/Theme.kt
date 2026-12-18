package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val StudioDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = OnElectricCyan,
    primaryContainer = ElectricCyanContainer,
    onPrimaryContainer = ElectricCyan,
    secondary = StudioAmber,
    onSecondary = Color(0xFF1F1600),
    secondaryContainer = StudioAmberContainer,
    onSecondaryContainer = StudioAmber,
    tertiary = SignalEmerald,
    onTertiary = Color(0xFF002110),
    tertiaryContainer = SignalEmeraldContainer,
    onTertiaryContainer = SignalEmerald,
    background = StudioBackground,
    onBackground = StudioTextPrimary,
    surface = StudioSurface,
    onSurface = StudioTextPrimary,
    surfaceVariant = StudioSurfaceElevated,
    onSurfaceVariant = StudioTextSecondary,
    surfaceContainerLowest = StudioBackground,
    surfaceContainerLow = StudioSurface,
    surfaceContainer = StudioSurfaceElevated,
    surfaceContainerHigh = StudioSurfaceHighest,
    surfaceContainerHighest = StudioSurfaceHighest,
    outline = StudioBorder,
    outlineVariant = StudioBorder,
    error = StudioCoral,
    onError = Color(0xFF280608),
    errorContainer = StudioCoralContainer,
    onErrorContainer = StudioCoral
)

private val StudioLightColorScheme = lightColorScheme(
    primary = LightStudioPrimary,
    onPrimary = Color.White,
    primaryContainer = LightStudioPrimaryContainer,
    onPrimaryContainer = Color(0xFF002933),
    secondary = StudioAmber,
    onSecondary = Color.Black,
    background = LightStudioBackground,
    onBackground = LightStudioTextPrimary,
    surface = LightStudioSurface,
    onSurface = LightStudioTextPrimary,
    surfaceVariant = LightStudioSurfaceVariant,
    onSurfaceVariant = LightStudioTextSecondary,
    outline = Color(0xFFCFD6E4),
    error = StudioCoral
)

val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

@Composable
fun CreativeStudioTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) StudioDarkColorScheme else StudioLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = StudioTypography,
        shapes = StudioShapes,
        content = content
    )
}
