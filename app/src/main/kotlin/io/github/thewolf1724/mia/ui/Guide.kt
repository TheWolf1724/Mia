package io.github.thewolf1724.mia.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.thewolf1724.mia.ui.icons.MiaIcons
import kotlinx.coroutines.launch

/** Guía breve de uso: cuatro pantallas con ilustraciones propias. Se usa en la bienvenida y desde Ajustes. */
const val GUIDE_PAGES = 4

@Composable
fun GuidePage(page: Int) {
    val (title, text) = when (page) {
        0 -> "Hoy, de un vistazo" to "El anillo es tu ciclo: cada segmento es un día. Los colores marcan la regla, la ventana fértil " +
            "estimada y el resto de fases; el punto grande es hoy. Debajo verás la próxima regla estimada y su margen."
        1 -> "Registra con +" to "El botón redondo del centro abre el registro del día. Toca «Me ha venido» cuando empiece la regla " +
            "y marca cómo estás con un toque: síntomas, ánimo, flujo, sueño… Lo que más uses aparecerá primero."
        2 -> "Tu calendario" to "Desliza entre meses. Los días de regla van rellenos; los previstos, con borde. Toca un día para ver " +
            "o editar lo registrado, o usa el calendario de «Regla» al registrar, o «Editar días de regla»: toca el primer día y luego el último."
        else -> "Avisos y a tu manera" to "En Ajustes eliges los recordatorios y sus horas, y en «Categorías y opciones» ocultas lo " +
            "que no uses o creas lo tuyo con su icono. Puedes volver a ver esta guía en Ajustes."
    }
    Spacer(Modifier.height(8.dp))
    Box(
        Modifier.fillMaxWidth().height(220.dp).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clearAndSetSemantics {},
        Alignment.Center,
    ) {
        when (page) {
            0 -> CycleRing(DEMO_RING, Modifier.width(180.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("15", style = MaterialTheme.typography.displaySmall)
                    Text("días", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            1 -> LogIllustration()
            2 -> CalendarIllustration()
            else -> CustomIllustration()
        }
    }
    Text(title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
    Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (page == 0) Disclaimer(FERTILE_WARNING)
}

@Composable
private fun LogIllustration() {
    val c = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        Box(Modifier.size(72.dp).clip(CircleShape).background(c.primary), Alignment.Center) {
            Icon(Icons.Rounded.Add, null, Modifier.size(36.dp), c.onPrimary)
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(
                listOf("flow_medium", "symptoms_cramps", "mood_calm"),
                listOf("energy_high", "sleep_good", "water"),
            ).forEachIndexed { row, ids ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ids.forEachIndexed { i, id ->
                        val on = row == 0 && i < 2
                        Box(
                            Modifier.size(48.dp).clip(CircleShape).background(if (on) c.primaryContainer else c.surfaceContainerHighest),
                            Alignment.Center,
                        ) { Icon(MiaIcons.vector(id), null, Modifier.size(26.dp), if (on) c.onPrimaryContainer else c.onSurfaceVariant) }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarIllustration() {
    val cycle = LocalCycleColors.current
    val grid = MaterialTheme.colorScheme.surfaceContainerHighest
    val today = MaterialTheme.colorScheme.onSurface
    Canvas(Modifier.size(width = 260.dp, height = 180.dp)) {
        val cols = 7; val rows = 5
        val step = minOf(size.width / cols, size.height / rows)
        val r = step * 0.36f
        val x0 = (size.width - step * cols) / 2 + step / 2
        val y0 = (size.height - step * rows) / 2 + step / 2
        for (d in 0 until cols * rows) {
            val center = Offset(x0 + (d % cols) * step, y0 + (d / cols) * step)
            when (d) {
                in 2..6 -> drawCircle(cycle.period, r, center)
                in 14..19 -> drawCircle(cycle.fertile, r, center)
                in 30..34 -> {
                    drawCircle(cycle.periodSoft, r, center)
                    drawCircle(cycle.period, r, center, style = Stroke(step * 0.05f))
                }
                else -> drawCircle(grid, r, center)
            }
            if (d == 18) drawCircle(cycle.ovulation, r * 1.12f, center, style = Stroke(step * 0.07f))
            if (d == 11) drawCircle(today, r * 1.12f, center, style = Stroke(step * 0.08f))
        }
    }
}

@Composable
private fun CustomIllustration() {
    val c = MaterialTheme.colorScheme
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            IconBadge(Icons.Rounded.NotificationsNone, c.secondaryContainer, c.onSecondaryContainer, 64.dp)
            IconBadge(Icons.Rounded.Tune, c.primaryContainer, c.onPrimaryContainer, 64.dp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("x_star", "x_flower", "x_book", "x_music", "x_paw").forEach { id ->
                Box(Modifier.size(40.dp).clip(CircleShape).background(c.surfaceContainerHighest), Alignment.Center) {
                    Icon(MiaIcons.vector(id), null, Modifier.size(22.dp), c.onSurfaceVariant)
                }
            }
        }
    }
}

/** La guía como subpantalla de Ajustes, con páginas deslizables. */
@Composable
fun GuideScreen(onBack: () -> Unit) {
    val pager = rememberPagerState { GUIDE_PAGES }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        PageHeader("Guía de uso", onBack)
        HorizontalPager(pager, Modifier.weight(1f)) { page ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Gutter),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) { GuidePage(page) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(GUIDE_PAGES) { i ->
                    Box(Modifier.size(8.dp).clip(CircleShape).background(
                        if (i == pager.currentPage) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant))
                }
            }
            Button({
                if (pager.currentPage < GUIDE_PAGES - 1) scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } else onBack()
            }, Modifier.heightIn(min = 56.dp).widthIn(min = 140.dp)) {
                Text(if (pager.currentPage < GUIDE_PAGES - 1) "Siguiente" else "Cerrar", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
