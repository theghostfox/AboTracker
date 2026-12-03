package de.local.abotracker.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import de.local.abotracker.model.AccentPreset
import de.local.abotracker.model.ThemeMode

@Composable
fun AboTrackerTheme(
    themeMode: ThemeMode,
    accentPreset: AccentPreset,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
    }

    val accent = Color(accentPreset.seedHex)
    val accentSoftLight = accent.copy(alpha = 0.14f)
    val accentSoftDark = accent.copy(alpha = 0.28f)

    val colorScheme = if (isDark) {
        val base = darkColorScheme(
            primary = accent,
            onPrimary = Color.White,
            primaryContainer = accentSoftDark,
            onPrimaryContainer = Color(0xFFE5ECFF),
            secondary = accent.copy(alpha = 0.85f),
            secondaryContainer = Color(0xFF262A34),
            onSecondaryContainer = Color(0xFFE2E8F0)
        )
        if (themeMode == ThemeMode.AMOLED) {
            base.copy(
                background = Color.Black,
                surface = Color.Black,
                surfaceVariant = Color(0xFF141416),
                surfaceContainerLowest = Color.Black,
                surfaceContainerLow = Color(0xFF0A0A0C),
                surfaceContainer = Color(0xFF111114),
                surfaceContainerHigh = Color(0xFF18181C),
                surfaceContainerHighest = Color(0xFF202026)
            )
        } else {
            base
        }
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = Color.White,
            primaryContainer = accentSoftLight,
            onPrimaryContainer = Color(0xFF0F172A),
            secondary = accent,
            secondaryContainer = Color(0xFFE8EEF7),
            onSecondaryContainer = Color(0xFF1E293B)
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
