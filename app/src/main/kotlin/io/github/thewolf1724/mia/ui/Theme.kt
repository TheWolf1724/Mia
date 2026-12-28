package io.github.thewolf1724.mia.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.thewolf1724.mia.R

/*
 * Sistema de diseño de MIA (docs/diseno/sistema-de-diseno.md).
 * Paleta propia «ciruela, arcilla y salvia» sobre fondo crema cálido; todos los pares de texto cumplen AA.
 */

/** Colores con significado propio del ciclo. «Soft» = relleno suave; el resto se puede usar como texto o trazo. */
data class CycleColors(
    val period: Color, val onPeriod: Color,
    val periodSoft: Color, val onPeriodSoft: Color,
    val fertile: Color, val onFertile: Color, val fertileStrong: Color,
    val ovulation: Color,
    val luteal: Color, val onLuteal: Color,
    val track: Color,
)

val LocalCycleColors = staticCompositionLocalOf { lightCycle }

private val lightCycle = CycleColors(
    period = Color(0xFFB0213F), onPeriod = Color.White,
    periodSoft = Color(0xFFFFDADF), onPeriodSoft = Color(0xFF5A0A1E),
    fertile = Color(0xFFCDEBD2), onFertile = Color(0xFF0B3A1C), fertileStrong = Color(0xFF3F7A52),
    ovulation = Color(0xFF8F5300),
    luteal = Color(0xFFE9E0F5), onLuteal = Color(0xFF2E2340),
    track = Color(0xFFF1E4EA),
)
private val darkCycle = CycleColors(
    period = Color(0xFFFFB1BD), onPeriod = Color(0xFF66001C),
    periodSoft = Color(0xFF6E1A2D), onPeriodSoft = Color(0xFFFFDADF),
    fertile = Color(0xFF24452D), onFertile = Color(0xFFCDEBD2), fertileStrong = Color(0xFF8FCB9C),
    ovulation = Color(0xFFFFBA5E),
    luteal = Color(0xFF3D3450), onLuteal = Color(0xFFE9E0F5),
    track = Color(0xFF33282F),
)

private val light = lightColorScheme(
    primary = Color(0xFF7A3A6A), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFD7F0), onPrimaryContainer = Color(0xFF35072D),
    secondary = Color(0xFF8A4B36), onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFDCCF), onSecondaryContainer = Color(0xFF3A1409),
    tertiary = Color(0xFF3F6646), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFCFEBCF), onTertiaryContainer = Color(0xFF0B2711),
    error = Color(0xFFB3261E), onError = Color.White, errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002),
    background = Color(0xFFFFF8F5), onBackground = Color(0xFF2A1F26),
    surface = Color(0xFFFFF8F5), onSurface = Color(0xFF2A1F26),
    surfaceVariant = Color(0xFFF1DEE7), onSurfaceVariant = Color(0xFF5C4B55),
    outline = Color(0xFF8A7882), outlineVariant = Color(0xFFDCC8D1),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFCF1F2),
    surfaceContainer = Color(0xFFF8ECEE), surfaceContainerHigh = Color(0xFFF3E6EB), surfaceContainerHighest = Color(0xFFEDE0E6),
    surfaceBright = Color(0xFFFFF8F5), surfaceDim = Color(0xFFE6D7DD),
    inverseSurface = Color(0xFF3F333A), inverseOnSurface = Color(0xFFFCEDF3), inversePrimary = Color(0xFFF3AEDD),
)
private val dark = darkColorScheme(
    primary = Color(0xFFF3AEDD), onPrimary = Color(0xFF4C1240),
    primaryContainer = Color(0xFF652A58), onPrimaryContainer = Color(0xFFFFD7F0),
    secondary = Color(0xFFFFB59C), onSecondary = Color(0xFF52200F),
    secondaryContainer = Color(0xFF6B3422), onSecondaryContainer = Color(0xFFFFDCCF),
    tertiary = Color(0xFFA9D3A9), onTertiary = Color(0xFF13381C),
    tertiaryContainer = Color(0xFF27492E), onTertiaryContainer = Color(0xFFCFEBCF),
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005), errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF1A1317), onBackground = Color(0xFFF1DEE7),
    surface = Color(0xFF1A1317), onSurface = Color(0xFFF1DEE7),
    surfaceVariant = Color(0xFF4F434A), onSurfaceVariant = Color(0xFFD7C1CC),
    outline = Color(0xFFA08D97), outlineVariant = Color(0xFF4F434A),
    surfaceContainerLowest = Color(0xFF140E12), surfaceContainerLow = Color(0xFF221A1F),
    surfaceContainer = Color(0xFF271E23), surfaceContainerHigh = Color(0xFF31272D), surfaceContainerHighest = Color(0xFF3C3238),
    surfaceBright = Color(0xFF41373D), surfaceDim = Color(0xFF1A1317),
    inverseSurface = Color(0xFFF1DEE7), inverseOnSurface = Color(0xFF3F333A), inversePrimary = Color(0xFF7A3A6A),
)

/** Nunito (SIL OFL 1.1), fuente variable empaquetada en res/font; licencia en docs/diseno/licencias/. */
@OptIn(ExperimentalTextApi::class)
private fun nunito(weight: Int) = Font(
    R.font.nunito, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

@OptIn(ExperimentalTextApi::class)
val Nunito = FontFamily(nunito(400), nunito(500), nunito(600), nunito(700), nunito(800))

private fun style(size: Int, line: Int, weight: Int, spacing: Double = 0.0) = TextStyle(
    fontFamily = Nunito, fontWeight = FontWeight(weight), fontSize = size.sp, lineHeight = line.sp, letterSpacing = spacing.sp,
)

private val typography = Typography(
    displayLarge = style(56, 60, 800, -1.0),
    displayMedium = style(44, 50, 800, -0.5),
    displaySmall = style(34, 40, 800, -0.25),
    headlineLarge = style(30, 36, 800),
    headlineMedium = style(26, 32, 800),
    headlineSmall = style(22, 28, 700),
    titleLarge = style(20, 26, 700),
    titleMedium = style(16, 22, 700, 0.1),
    titleSmall = style(14, 20, 700, 0.1),
    bodyLarge = style(16, 24, 500, 0.15),
    bodyMedium = style(14, 20, 500, 0.2),
    bodySmall = style(12, 16, 500, 0.3),
    labelLarge = style(14, 20, 700, 0.1),
    labelMedium = style(12, 16, 700, 0.4),
    labelSmall = style(11, 16, 700, 0.4),
)

private val shapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun MiaTheme(content: @Composable () -> Unit) {
    val night = isSystemInDarkTheme()
    CompositionLocalProvider(LocalCycleColors provides if (night) darkCycle else lightCycle) {
        MaterialTheme(colorScheme = if (night) dark else light, typography = typography, shapes = shapes, content = content)
    }
}
