package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val QuickSolveDarkColorScheme = darkColorScheme(
    primary = VoltCyan,
    onPrimary = OnVoltCyan,
    primaryContainer = VoltCyanDim,
    onPrimaryContainer = InkPrimary,
    secondary = LaserLime,
    onSecondary = OnLaserLime,
    secondaryContainer = LaserLimeDim,
    onSecondaryContainer = LaserLime,
    tertiary = SignalAmber,
    onTertiary = OnSignalAmber,
    tertiaryContainer = SignalAmberDim,
    onTertiaryContainer = SignalAmber,
    error = AlertCoral,
    onError = OnAlertCoral,
    errorContainer = AlertCoralDim,
    onErrorContainer = AlertCoral,
    background = ObsidianCanvas,
    onBackground = InkPrimary,
    surface = ObsidianSurface,
    onSurface = InkPrimary,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = ObsidianCanvas,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceHigh,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    outline = ObsidianBorder,
    outlineVariant = ObsidianBorderSubtle,
)

private val QuickSolveShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun QuickSolveTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = QuickSolveDarkColorScheme,
        typography = QuickSolveTypography,
        shapes = QuickSolveShapes,
        content = content,
    )
}
