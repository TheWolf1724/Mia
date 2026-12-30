package io.github.thewolf1724.mia.ui

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.remember
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.thewolf1724.mia.ui.icons.MiaIcons
import io.github.thewolf1724.mia.ui.icons.IconRefs
import io.github.thewolf1724.mia.core.*
import io.github.thewolf1724.mia.engine.Forecast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@Composable
fun AnalysisScreen(today: LocalDate) {
    val reauth = rememberReauth()
    val context = LocalContext.current
    val repo = rememberRepo()
    val periods by repo.periods.collectAsStateWithLifecycle(emptyList())
    val categories by repo.categories.collectAsStateWithLifecycle(emptyList())
    val options by repo.options.collectAsStateWithLifecycle(emptyList())
    val settings by repo.settings.collectAsStateWithLifecycle(Settings())
    val forecastFlow = remember(today) { repo.forecast(today) }
    val forecast by forecastFlow.collectAsStateWithLifecycle(null)
    val entriesFlow = remember(today) { repo.entries(today.minusYears(3), today) }
    val entries by entriesFlow.collectAsStateWithLifecycle(emptyList())
    var withNotes by rememberSaveable { mutableStateOf(false) }

    val rows = remember(periods) { cycleRows(periods) }
    val lengths = rows.mapNotNull { it.length }
    val luteal = forecast?.lutealDays ?: settings.lutealLength ?: 13
    val byPhase = remember(entries, periods, categories, options, luteal) { symptomsByPhase(entries, periods, categories, options, luteal) }
    fun series(key: String, since: LocalDate): List<Pair<LocalDate, Double>> {
        val id = categories.firstOrNull { it.key == key }?.id
        return entries.filter { it.categoryId == id && it.value != null && it.date >= since }
            .map { it.date to it.value!! }.sortedBy { it.first }
    }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri: Uri? ->
        Session.pickerSince = 0L
        if (uri != null) {
            val notes = withNotes
            val app = context.applicationContext
            appScope.launch {
                val wasEmpty = withContext(Dispatchers.IO) { app.contentResolver.isEmptyDocument(uri) }
                val ok = withContext(Dispatchers.IO) {
                    // Se lee de la base, no de la pantalla: tras girar el móvil la pantalla puede estar aún vacía.
                    runCatching {
                        val all = repo.periods.first()
                        val cats = repo.categories.first()
                        val opts = repo.options.first()
                        val logged = repo.entries(today.minusYears(3), today).first()
                        val prefs = repo.settings.first()
                        val current = repo.forecast(today).first()
                        val text = report(today, prefs, current, cycleRows(all),
                            symptomsByPhase(logged, all, cats, opts, current.lutealDays ?: prefs.lutealLength ?: 13), cats, opts, logged, notes)
                        app.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) } }.isSuccess
                }
                if (!ok && wasEmpty) runCatching { DocumentsContract.deleteDocument(app.contentResolver, uri) }
                app.toast(if (ok) "Informe guardado" else "No se ha podido guardar el informe")
            }
        }
    }

    Page("Análisis") {
        val seen = observed(rows, today)
        StatTiles(seen, rows.size, lengths)
        if (lengths.isNotEmpty()) Section("Duración de tus ciclos", Icons.Rounded.BarChart) {
            CycleBars(rows.filter { it.length != null }.takeLast(8), seen.cycle)
        } else Section(container = MaterialTheme.colorScheme.secondaryContainer) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.AutoGraph, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                Text("Con dos reglas registradas empezarás a ver tus ciclos aquí.", color = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        }
        if (rows.isNotEmpty()) Section("Historial", Icons.Rounded.History) { History(rows.asReversed().take(12)) }
        PhaseCards(byPhase)
        Section("Temperatura basal", MiaIcons.vector("temperature")) {
            Text("Últimos 90 días", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LineChart(series(Keys.TEMPERATURE, today.minusDays(90)), "°C")
        }
        Section("Peso", MiaIcons.vector("weight")) {
            Text("Último año", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LineChart(series(Keys.WEIGHT, today.minusYears(1)), "kg")
        }
        Section("Informe para tu médico", Icons.Rounded.Description) {
            Text("Un archivo de texto con tus ciclos y síntomas. Se guarda sin cifrar donde tú elijas.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                SwitchRow("Incluir mis notas", withNotes) { withNotes = it }
            }
            BigButton("Guardar informe", icon = Icons.Rounded.SaveAlt) {
                reauth("Guardar el informe") { Session.launchPicker(context) { save.launch("informe-$today.txt") } }
            }
        }
        Disclaimer("MIA es una ayuda, no un producto sanitario: no diagnostica ni sirve como anticonceptivo.")
    }
}

@Composable
private fun StatTiles(seen: Observed, cycles: Int, lengths: List<Int>) {
    val tiles = listOf(
        Triple("Ciclo medio", seen.cycle?.let { it.clean() }, "días"),
        Triple("Regla media", seen.period?.let { it.clean() }, "días"),
        Triple("Cambio entre ciclos", seen.difference?.let { it.clean() }, "días (mediana)"),
        Triple("Más corto / largo", lengths.takeIf { it.isNotEmpty() }?.let { "${it.min()}–${it.max()}" }, "días · $cycles ${if (cycles == 1) "regla" else "reglas"}"),
    )
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        tiles.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { (label, value, unit) ->
                    Surface(Modifier.weight(1f).fillMaxHeight(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                        Column(Modifier.padding(16.dp).semantics(mergeDescendants = true) {}) {
                            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(value ?: "—", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                            Text(unit, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

/** Barras verticales con la duración de cada ciclo, su valor encima, el mes debajo y la media discontinua. */
@Composable
private fun CycleBars(rows: List<CycleRow>, average: Double?) {
    val bar = MaterialTheme.colorScheme.primary
    val avgColor = LocalCycleColors.current.ovulation
    val grid = MaterialTheme.colorScheme.outlineVariant
    val values = rows.map { it.length!! }
    val max = (values.max().coerceAtLeast(average?.toInt() ?: 0) + 4).coerceAtLeast(1)
    val label = "Duración de ciclos en días: " + rows.joinToString { "${it.start.tiny()}, ${it.length}" } +
        (average?.let { ". Media ${it.clean()}" } ?: "")
    val labelHeight = with(LocalDensity.current) { MaterialTheme.typography.labelMedium.lineHeight.toPx() + 2.dp.toPx() }
    Column(Modifier.semantics(mergeDescendants = true) { contentDescription = label }) {
        Row(Modifier.fillMaxWidth().height(160.dp).drawBehind {
            if (average != null) {
                val area = size.height - labelHeight
                val y = size.height - area * (average / max).toFloat() * 0.86f
                drawLine(avgColor, Offset(0f, y), Offset(size.width, y), 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())))
            }
            drawLine(grid, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
        }, verticalAlignment = Alignment.Bottom) {
            val slots = values.size.coerceAtLeast(6)
            values.forEach { v ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$v", style = MaterialTheme.typography.labelMedium)
                    Box(Modifier.padding(top = 2.dp).fillMaxWidth(0.62f).fillMaxHeight(v.toFloat() / max * 0.86f)
                        .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)).background(bar))
                }
            }
            repeat(slots - values.size) { Spacer(Modifier.weight(1f)) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            rows.forEach {
                Text(it.start.format(MONTH), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 1)
            }
            repeat(values.size.coerceAtLeast(6) - values.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    if (average != null) LegendDot(avgColor, "Media: ${average.clean()} días") {
        Box(Modifier.width(16.dp).height(3.dp).background(avgColor))
    }
}

private val MONTH = java.time.format.DateTimeFormatter.ofPattern("MMM", ES)

/** Cada ciclo como una barra: la parte de regla en granate y el resto en la pista. */
@Composable
private fun History(rows: List<CycleRow>) {
    val c = LocalCycleColors.current
    val longest = rows.maxOf { it.length ?: it.periodDays }.coerceAtLeast(28)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        rows.forEach { r ->
            val total = r.length ?: r.periodDays
            Column(Modifier.semantics(mergeDescendants = true) {
                contentDescription = "${r.start.full()}: regla ${days(r.periodDays.toLong())}, " + (r.length?.let { "ciclo de $it días" } ?: "ciclo en curso")
            }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(r.start.full(), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                    Text(r.length?.let { "$it días" } ?: "en curso", style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(total.toFloat() / longest).height(12.dp).clip(CircleShape).background(c.track)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(r.periodDays.toFloat() / total).background(c.period))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhaseCards(byPhase: Map<Phase, List<Pair<Option, Int>>>) {
    val c = LocalCycleColors.current
    Section("Lo más frecuente en cada fase", Icons.Rounded.DonutLarge) {
        if (byPhase.isEmpty()) Text("Registra síntomas o ánimo para ver patrones.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Phase.entries.forEach { phase ->
            val top = byPhase[phase] ?: return@forEach
            val color = when (phase) {
                Phase.PERIOD -> c.period
                Phase.FOLLICULAR -> MaterialTheme.colorScheme.secondary
                Phase.FERTILE -> c.fertileStrong
                Phase.LUTEAL -> MaterialTheme.colorScheme.primary
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(color))
                    Text(phase.label, style = MaterialTheme.typography.titleSmall)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    top.forEach { (option, n) ->
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                            Row(Modifier.padding(start = 8.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(option.icon, null, Modifier.size(18.dp), color)
                                Text("${option.name} · $n", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
        if (byPhase.isNotEmpty()) Disclaimer("Las fases salvo la regla son estimadas.")
    }
}

@Composable
private fun LineChart(points: List<Pair<LocalDate, Double>>, unit: String) {
    if (points.isEmpty()) {
        Text("Sin datos todavía. Puedes apuntarlo en el registro del día.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val color = MaterialTheme.colorScheme.primary
    val fill = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
    val grid = MaterialTheme.colorScheme.outlineVariant
    val low = points.minOf { it.second }
    val high = points.maxOf { it.second }
    val span = ChronoUnit.DAYS.between(points.first().first, points.last().first).coerceAtLeast(1)
    val summary = "De ${points.first().first.short()} a ${points.last().first.short()}: mínimo ${low.clean()}, " +
        "máximo ${high.clean()}, último ${points.last().second.clean()} $unit"
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(points.last().second.clean(), style = MaterialTheme.typography.headlineMedium)
        Text(" $unit · último", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Row(Modifier.height(140.dp)) {
        Column(Modifier.fillMaxHeight().padding(end = 8.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Text(high.clean(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(low.clean(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Canvas(Modifier.weight(1f).fillMaxHeight().padding(vertical = 8.dp).semantics { contentDescription = summary }) {
            fun at(p: Pair<LocalDate, Double>) = Offset(
                if (points.size == 1) size.width / 2 else size.width * ChronoUnit.DAYS.between(points.first().first, p.first) / span,
                if (high == low) size.height / 2 else (size.height * (1 - (p.second - low) / (high - low))).toFloat(),
            )
            listOf(0f, size.height / 2, size.height).forEach { y -> drawLine(grid, Offset(0f, y), Offset(size.width, y), 1.dp.toPx()) }
            if (points.size > 1) {
                val area = Path().apply {
                    moveTo(at(points.first()).x, size.height)
                    points.forEach { lineTo(at(it).x, at(it).y) }
                    lineTo(at(points.last()).x, size.height)
                    close()
                }
                drawPath(area, fill)
            }
            points.zipWithNext { a, b -> drawLine(color, at(a), at(b), strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round) }
            points.forEach { drawCircle(color, 3.5.dp.toPx(), at(it)) }
        }
    }
    Row(Modifier.fillMaxWidth().padding(start = 32.dp)) {
        Text(points.first().first.tiny(), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(points.last().first.tiny(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun report(
    today: LocalDate, settings: Settings, f: Forecast?, rows: List<CycleRow>, byPhase: Map<Phase, List<Pair<Option, Int>>>,
    categories: List<Category>, options: List<Option>, entries: List<Entry>, withNotes: Boolean,
): String = buildString {
    appendLine("INFORME DE CICLO - MIA")
    appendLine("Fecha: ${today.full()}")
    appendLine("Modo: ${settings.mode.label}")
    settings.birthYear?.let { appendLine("Año de nacimiento: $it") }
    appendLine("Datos registrados por la propia persona. No es un diagnóstico.")
    appendLine()
    appendLine("RESUMEN")
    val seen = observed(rows, today)
    seen.cycle?.let { appendLine("Ciclo medio: ${it.clean()} días (${seen.cycles} ciclos registrados)") }
    seen.period?.let { appendLine("Regla media: ${it.clean()} días (${seen.periods} reglas registradas)") }
    seen.difference?.let { appendLine("Diferencia entre ciclos seguidos (mediana): ${it.clean()} días") }
    appendLine()
    appendLine("HISTORIAL (inicio; días de regla; duración del ciclo)")
    rows.asReversed().forEach { appendLine("${it.start.full()}; ${it.periodDays}; ${it.length ?: "en curso"}") }
    appendLine()
    appendLine("SÍNTOMAS MÁS FRECUENTES POR FASE (fases estimadas)")
    byPhase.entries.sortedBy { it.key }.forEach { (phase, top) ->
        appendLine("${phase.label}: " + top.joinToString { "${it.first.name} (${it.second})" })
    }
    // Últimos 90 días de lo relevante para una consulta. Lo demás solo si se piden las notas.
    val since = today.minusDays(90)
    appendLine()
    appendLine("DETALLE DE LOS ÚLTIMOS 90 DÍAS")
    val relevant = categories.filter {
        it.key in setOf(Keys.FLOW, Keys.SYMPTOMS, Keys.TEMPERATURE, Keys.WEIGHT, Keys.LH_TEST) || (withNotes && it.kind == Kind.TEXT)
    }.associateBy { it.id }
    val names = options.associate { it.id to it.name }
    entries.filter { it.date >= since && it.categoryId in relevant }.groupBy { it.date }.toSortedMap().forEach { (date, list) ->
        appendLine(date.full() + ": " + list.joinToString("; ") { e ->
            val c = relevant.getValue(e.categoryId)
            val what = e.optionId?.let { names[it] } ?: e.value?.let { "${it.clean()} ${c.unit}".trim() } ?: e.text.orEmpty()
            "${c.name}: $what" + if (e.intensity > 0) " (intensidad ${e.intensity}/3)" else ""
        })
    }
}
