package io.github.thewolf1724.mia.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import io.github.thewolf1724.mia.engine.Forecast
import io.github.thewolf1724.mia.engine.Period
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Fase de un día dentro del anillo. */
enum class RingPhase { PERIOD, FOLLICULAR, FERTILE, OVULATION, LUTEAL, UNKNOWN }

/** Ciclo en curso visto como días 1..length. [today] es 1-based. */
data class RingModel(val start: LocalDate, val length: Int, val today: Int, val phases: List<RingPhase>) {
    val todayPhase: RingPhase get() = phases[today - 1]
}

/** Construye el anillo del ciclo en curso; null si aún no hay ninguna regla registrada. */
fun ringModel(f: Forecast, periods: List<Period>, today: LocalDate, showFertile: Boolean): RingModel? {
    val last = periods.filter { !it.start.isAfter(today) }.maxByOrNull { it.start } ?: return null
    val day = ChronoUnit.DAYS.between(last.start, today).toInt() + 1
    if (day < 1 || day > 100) return null // p. ej. embarazo: el anillo deja de tener sentido
    val next = f.upcoming.firstOrNull()?.periodStart?.takeIf { it.isAfter(last.start) }
    val expected = next?.let { ChronoUnit.DAYS.between(last.start, it).toInt() } ?: f.averageCycle?.roundToInt() ?: 28
    val length = maxOf(expected.coerceIn(15, 100), day)
    fun index(d: LocalDate) = ChronoUnit.DAYS.between(last.start, d).toInt() + 1
    val periodEnd = index(last.end)
    val fertile = f.currentFertile?.let { index(it.from)..index(it.to) }
    val ovulation = f.currentOvulation?.let(::index)
    val phases = (1..length).map { i ->
        when {
            i <= periodEnd -> RingPhase.PERIOD
            showFertile && ovulation != null && i == ovulation -> RingPhase.OVULATION
            showFertile && fertile != null && i in fertile -> RingPhase.FERTILE
            ovulation != null && i > ovulation -> RingPhase.LUTEAL
            fertile != null && i > fertile.last -> RingPhase.LUTEAL
            // Sin estimación de ovulación no se inventa una fase.
            ovulation == null && fertile == null -> RingPhase.UNKNOWN
            else -> RingPhase.FOLLICULAR
        }
    }
    return RingModel(last.start, length, day, phases)
}

@Composable
fun RingPhase.color(): Color {
    val c = LocalCycleColors.current
    return when (this) {
        RingPhase.PERIOD -> c.period
        RingPhase.FOLLICULAR -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)
        RingPhase.FERTILE -> c.fertileStrong
        RingPhase.OVULATION -> c.ovulation
        RingPhase.LUTEAL -> MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
        RingPhase.UNKNOWN -> MaterialTheme.colorScheme.outlineVariant
    }
}

val RingPhase.label: String
    get() = when (this) {
        RingPhase.PERIOD -> "Regla"
        RingPhase.FOLLICULAR -> "Fase folicular"
        RingPhase.FERTILE -> "Ventana fértil (estimada)"
        RingPhase.OVULATION -> "Ovulación (estimada)"
        RingPhase.LUTEAL -> "Fase lútea (estimada)"
        RingPhase.UNKNOWN -> "Sin fase estimada"
    }

val RingPhase.short: String
    get() = when (this) {
        RingPhase.PERIOD -> "Regla"
        RingPhase.FOLLICULAR -> "Folicular"
        RingPhase.FERTILE -> "Fértil"
        RingPhase.OVULATION -> "Ovulación"
        RingPhase.LUTEAL -> "Lútea"
        RingPhase.UNKNOWN -> ""
    }

/**
 * Anillo del ciclo: un segmento por día, coloreado por fase; los días pasados en color pleno y los futuros
 * atenuados; un marcador blanco señala hoy. Sin modelo dibuja solo la pista (estado vacío).
 */
@Composable
fun CycleRing(model: RingModel?, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit = {}) {
    val track = LocalCycleColors.current.track
    val colors = RingPhase.entries.associateWith { it.color() }
    val marker = MaterialTheme.colorScheme.surface
    val markerEdge = MaterialTheme.colorScheme.onSurface
    Box(modifier.aspectRatio(1f), Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = size.minDimension * 0.085f
            val radius = (size.minDimension - stroke) / 2 - stroke * 0.35f
            val topLeft = Offset(center.x - radius, center.y - radius)
            val arcSize = Size(radius * 2, radius * 2)
            drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
            if (model == null) return@Canvas
            val sweep = 360f / model.length
            val gap = if (model.length <= 45) sweep * 0.16f else 0f
            model.phases.forEachIndexed { i, phase ->
                val past = i + 1 <= model.today
                val color = colors.getValue(phase).let { if (past) it else it.copy(alpha = it.alpha * 0.55f) }
                drawArc(color, -90f + i * sweep + gap / 2, sweep - gap, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Butt))
            }
            val angle = Math.toRadians((-90.0 + (model.today - 0.5) * sweep))
            val pos = Offset(center.x + radius * cos(angle).toFloat(), center.y + radius * sin(angle).toFloat())
            drawCircle(markerEdge, stroke * 0.78f, pos)
            drawCircle(marker, stroke * 0.78f - 3.dp.toPx(), pos)
            drawCircle(colors.getValue(model.todayPhase), stroke * 0.32f, pos)
        }
        content()
    }
}

/** Anillo de muestra (sin datos de nadie) para la bienvenida y «Acerca de». */
val DEMO_RING = RingModel(
    LocalDate.of(2000, 1, 1), 28, 12,
    List(28) { i ->
        val d = i + 1
        when {
            d <= 5 -> RingPhase.PERIOD
            d == 14 -> RingPhase.OVULATION
            d in 9..13 -> RingPhase.FERTILE
            d > 14 -> RingPhase.LUTEAL
            else -> RingPhase.FOLLICULAR
        }
    },
)
