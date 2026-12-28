package io.github.thewolf1724.mia.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Colores con significado propio (regla, ventana fértil, ovulación). */
data class CycleColors(val period: Color, val onPeriod: Color, val fertile: Color, val onFertile: Color, val ovulation: Color)

val LocalCycleColors = staticCompositionLocalOf { lightCycle }

private val lightCycle = CycleColors(Color(0xFF9E2F62), Color.White, Color(0xFFC4EBE4), Color(0xFF00382F), Color(0xFF8A5A00))
private val darkCycle = CycleColors(Color(0xFFFFB0CD), Color(0xFF5E1135), Color(0xFF14524A), Color(0xFFD0F5EE), Color(0xFFFFC862))

private val light = lightColorScheme(
    primary = Color(0xFF6B4E9B), onPrimary = Color.White, primaryContainer = Color(0xFFEADDFF), onPrimaryContainer = Color(0xFF250E52),
    secondary = Color(0xFF625B71), secondaryContainer = Color(0xFFE8DEF8), onSecondaryContainer = Color(0xFF1E192B),
    tertiary = Color(0xFF1F6F65), tertiaryContainer = Color(0xFFC4EBE4), onTertiaryContainer = Color(0xFF00382F),
    background = Color(0xFFFDF8FF), surface = Color(0xFFFDF8FF), surfaceVariant = Color(0xFFE8E0EB),
    surfaceContainerLow = Color(0xFFF7F1FA), surfaceContainer = Color(0xFFF2ECF5), surfaceContainerHigh = Color(0xFFECE6F0),
    surfaceContainerHighest = Color(0xFFE6E0E9),
)
private val dark = darkColorScheme(
    primary = Color(0xFFD3BBFF), onPrimary = Color(0xFF3A1E69), primaryContainer = Color(0xFF523681), onPrimaryContainer = Color(0xFFEADDFF),
    secondary = Color(0xFFCCC2DC), secondaryContainer = Color(0xFF4A4458), onSecondaryContainer = Color(0xFFE8DEF8),
    tertiary = Color(0xFF9FD8CE), tertiaryContainer = Color(0xFF14524A), onTertiaryContainer = Color(0xFFD0F5EE),
    background = Color(0xFF141118), surface = Color(0xFF141118), surfaceVariant = Color(0xFF49454E),
    surfaceContainerLow = Color(0xFF1C1921), surfaceContainer = Color(0xFF211D26), surfaceContainerHigh = Color(0xFF2B2731),
    surfaceContainerHighest = Color(0xFF36323C),
)

@Composable
fun MiaTheme(content: @Composable () -> Unit) {
    val night = isSystemInDarkTheme()
    CompositionLocalProvider(LocalCycleColors provides if (night) darkCycle else lightCycle) {
        MaterialTheme(colorScheme = if (night) dark else light, content = content)
    }
}
