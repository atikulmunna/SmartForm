package com.app.smartform.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

/**
 * SmartForm commits to a single dark, athletic "neon" identity — no light mode and
 * no wallpaper-driven dynamic color, so the brand looks the same on every device
 * and reads well over a live camera feed.
 */
private val SmartFormColors = darkColorScheme(
    primary = NeonLime,
    onPrimary = Charcoal900,
    primaryContainer = LimeContainer,
    onPrimaryContainer = OnLimeContainer,

    secondary = ElectricCyan,
    onSecondary = Charcoal900,
    secondaryContainer = TealContainer,
    onSecondaryContainer = OnTealContainer,

    tertiary = SoftViolet,
    onTertiary = Charcoal900,
    tertiaryContainer = VioletContainer,
    onTertiaryContainer = OnVioletContainer,

    background = Charcoal900,
    onBackground = InkHigh,

    surface = Charcoal800,
    onSurface = InkHigh,
    surfaceVariant = Charcoal700,
    onSurfaceVariant = InkMuted,
    surfaceContainer = Charcoal700,
    surfaceContainerHigh = Charcoal600,
    surfaceContainerHighest = Charcoal600,

    error = NeonRed,
    onError = Charcoal900,
    errorContainer = RedContainer,
    onErrorContainer = OnRedContainer,

    outline = OutlineDim,
    outlineVariant = OutlineFaint,
)

@Composable
fun SmartFormTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = SmartFormColors,
        typography = Typography,
        content = content
    )
}
