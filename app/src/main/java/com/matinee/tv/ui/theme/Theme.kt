package com.matinee.tv.ui.theme

import androidx.compose.material3.darkColorScheme as m3DarkColorScheme
import androidx.compose.runtime.Composable
import androidx.tv.material3.MaterialTheme as TvMaterialTheme
import androidx.tv.material3.darkColorScheme as tvDarkColorScheme
import androidx.compose.material3.MaterialTheme as M3MaterialTheme

private val TvColorScheme = tvDarkColorScheme(
    primary = MatineeColors.AntiqueGold,
    onPrimary = MatineeColors.ObsidianBackground,
    primaryContainer = MatineeColors.AntiqueGoldMuted,
    onPrimaryContainer = MatineeColors.TextPrimary,
    secondary = MatineeColors.AntiqueGoldBright,
    onSecondary = MatineeColors.ObsidianBackground,
    secondaryContainer = MatineeColors.SlateElevated,
    onSecondaryContainer = MatineeColors.TextPrimary,
    background = MatineeColors.ObsidianBackground,
    onBackground = MatineeColors.TextPrimary,
    surface = MatineeColors.ObsidianSurface,
    onSurface = MatineeColors.TextPrimary,
    surfaceVariant = MatineeColors.SlateCard,
    onSurfaceVariant = MatineeColors.TextSecondary,
    border = MatineeColors.HairlineBorder,
    error = MatineeColors.StatusError,
    onError = MatineeColors.TextPrimary
)

private val M3ColorScheme = m3DarkColorScheme(
    primary = MatineeColors.AntiqueGold,
    onPrimary = MatineeColors.ObsidianBackground,
    primaryContainer = MatineeColors.AntiqueGoldMuted,
    onPrimaryContainer = MatineeColors.TextPrimary,
    secondary = MatineeColors.AntiqueGoldBright,
    onSecondary = MatineeColors.ObsidianBackground,
    background = MatineeColors.ObsidianBackground,
    onBackground = MatineeColors.TextPrimary,
    surface = MatineeColors.SlateCard,
    onSurface = MatineeColors.TextPrimary,
    surfaceVariant = MatineeColors.SlateElevated,
    onSurfaceVariant = MatineeColors.TextSecondary,
    outline = MatineeColors.HairlineBorder,
    error = MatineeColors.StatusError,
    onError = MatineeColors.TextPrimary
)

@Composable
fun MatineeTheme(content: @Composable () -> Unit) {
    M3MaterialTheme(colorScheme = M3ColorScheme) {
        TvMaterialTheme(
            colorScheme = TvColorScheme,
            typography = MatineeTypography,
            content = content
        )
    }
}
