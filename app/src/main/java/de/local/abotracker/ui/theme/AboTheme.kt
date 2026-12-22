package de.local.abotracker.ui.theme

import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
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

    // Statusleisten-Symbole passend zum App-Theme (nicht zum System-Theme) einfärben
    val activity = LocalContext.current as? ComponentActivity
    DisposableEffect(activity, isDark) {
        activity?.enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.Transparent.toArgb(), Color.Transparent.toArgb()) { isDark },
            navigationBarStyle = SystemBarStyle.auto(Color.Transparent.toArgb(), Color.Transparent.toArgb()) { isDark }
        )
        onDispose {}
    }

    // Ein neues ColorScheme-Objekt würde bei jeder Änderung die gesamte Oberfläche neu zeichnen
    val colorScheme = remember(isDark, themeMode, accentPreset) {
        createColorScheme(isDark, amoled = themeMode == ThemeMode.AMOLED, accent = Color(accentPreset.seedHex))
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}

private fun createColorScheme(isDark: Boolean, amoled: Boolean, accent: Color): ColorScheme {
    // Deckend gemischt: Halbtransparent würde z. B. unter dem „+“-Button der Listeninhalt durchscheinen
    val accentSoftLight = accent.copy(alpha = 0.14f).compositeOver(Color.White)
    val accentSoftDark = accent.copy(alpha = 0.28f).compositeOver(if (amoled) Color.Black else Color(0xFF141218))

    return if (isDark) {
        val base = darkColorScheme(
            primary = accent,
            onPrimary = Color.White,
            primaryContainer = accentSoftDark,
            onPrimaryContainer = Color(0xFFE5ECFF),
            secondary = accent.copy(alpha = 0.85f),
            secondaryContainer = Color(0xFF262A34),
            onSecondaryContainer = Color(0xFFE2E8F0)
        )
        if (amoled) {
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
}
