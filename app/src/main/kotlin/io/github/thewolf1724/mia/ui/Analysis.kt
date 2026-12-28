package io.github.thewolf1724.mia.ui

import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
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
import io.github.thewolf1724.mia.core.*
import io.github.thewolf1724.mia.engine.Forecast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@Composable
fun AnalysisScreen(today: LocalDate) {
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

    val rows = cycleRows(periods)
    val lengths = rows.mapNotNull { it.length }
    val byPhase = symptomsByPhase(entries, periods, categories, options, settings.lutealLength ?: 13)
    fun series(key: String, since: LocalDate): List<Pair<LocalDate, Double>> {
        val id = categories.firstOrNull { it.key == key }?.id
        return entries.filter { it.categoryId == id && it.value != null && it.date >= since }
            .map { it.date to it.value!! }.sortedBy { it.first }
    }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri: Uri? ->
        Session.pickerSince = 0L
        if (uri != null) {
            val text = report(today, settings, forecast, rows, byPhase, categories, options, entries, withNotes)
            val app = context.applicationContext
            appScope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching { app.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) } }.isSuccess
                }
                if (!ok) runCatching { DocumentsContract.deleteDocument(app.contentResolver, uri) }
                app.toast(if (ok) "Informe guardado" else "No se ha podido guardar el informe")
            }
        }
    }

    Page("Análisis") {
        Section("Resumen") {
            if (lengths.isEmpty()) Text("Con dos reglas registradas empezarás a ver tus ciclos.")
            forecast?.averageCycle?.let { Text("Ciclo medio: ${it.clean()} días") }
            forecast?.averagePeriod?.let { Text("Regla media: ${it.clean()} días") }
            forecast?.variability?.let { Text("Variabilidad: ±${it.clean()} días") }
            if (lengths.isNotEmpty()) Text("Ciclo más corto: ${lengths.min()} · más largo: ${lengths.max()} días")
        }
        if (lengths.isNotEmpty()) Section("Duración de los últimos ciclos") {
            BarChart(lengths.takeLast(12))
        }
        if (rows.isNotEmpty()) Section("Historial") {
            rows.asReversed().take(24).forEach {
                Text("${it.start.full()} · regla ${days(it.periodDays.toLong())} · " + (it.length?.let { l -> "ciclo $l días" } ?: "ciclo en curso"))
            }
        }
        Section("Temperatura basal (90 días)") { LineChart(series(Keys.TEMPERATURE, today.minusDays(90)), "grados") }
        Section("Peso (último año)") { LineChart(series(Keys.WEIGHT, today.minusYears(1)), "kg") }
        Section("Lo más frecuente en cada fase") {
            if (byPhase.isEmpty()) Text("Registra síntomas o ánimo para ver patrones.")
            Phase.entries.forEach { phase ->
                byPhase[phase]?.let { top ->
                    Text(phase.label, style = MaterialTheme.typography.labelLarge)
                    Text(top.joinToString(" · ") { "${it.first} (${it.second})" })
                }
            }
        }
        Section("Informe para tu médico") {
            Text("Un archivo de texto con tus ciclos y síntomas. Se guarda sin cifrar donde tú elijas.")
            SwitchRow("Incluir mis notas", withNotes) { withNotes = it }
            Button({ Session.launchPicker(context) { save.launch("informe-$today.txt") } }) { Text("Guardar informe") }
        }
    }
}

@Composable
private fun BarChart(values: List<Int>) {
    val color = MaterialTheme.colorScheme.primary
    val max = values.max().coerceAtLeast(1)
    Canvas(Modifier.fillMaxWidth().height(120.dp).semantics { contentDescription = "Duración de ciclos en días: ${values.joinToString()}" }) {
        val slot = size.width / values.size.coerceAtLeast(6)
        values.forEachIndexed { i, v ->
            val h = size.height * v / max
            drawRect(color, Offset(i * slot + slot * 0.15f, size.height - h), Size(slot * 0.7f, h))
        }
    }
    Text(values.joinToString("  ·  ") + " días", style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun LineChart(points: List<Pair<LocalDate, Double>>, unit: String) {
    if (points.isEmpty()) {
        Text("Sin datos todavía.")
        return
    }
    val color = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val low = points.minOf { it.second }
    val high = points.maxOf { it.second }
    val span = ChronoUnit.DAYS.between(points.first().first, points.last().first).coerceAtLeast(1)
    val summary = "De ${points.first().first.short()} a ${points.last().first.short()}: mínimo ${low.clean()}, " +
        "máximo ${high.clean()}, último ${points.last().second.clean()} $unit"
    Canvas(Modifier.fillMaxWidth().height(140.dp).padding(4.dp).semantics { contentDescription = summary }) {
        fun at(p: Pair<LocalDate, Double>) = Offset(
            if (points.size == 1) size.width / 2 else size.width * ChronoUnit.DAYS.between(points.first().first, p.first) / span,
            if (high == low) size.height / 2 else (size.height * (1 - (p.second - low) / (high - low))).toFloat(),
        )
        drawLine(grid, Offset(0f, 0f), Offset(size.width, 0f))
        drawLine(grid, Offset(0f, size.height), Offset(size.width, size.height))
        points.zipWithNext { a, b -> drawLine(color, at(a), at(b), strokeWidth = 2.dp.toPx()) }
        points.forEach { drawCircle(color, 3.dp.toPx(), at(it)) }
    }
    Text(summary, style = MaterialTheme.typography.bodySmall)
}

private fun report(
    today: LocalDate, settings: Settings, f: Forecast?, rows: List<CycleRow>, byPhase: Map<Phase, List<Pair<String, Int>>>,
    categories: List<Category>, options: List<Option>, entries: List<Entry>, withNotes: Boolean,
): String = buildString {
    appendLine("INFORME DE CICLO - MIA")
    appendLine("Fecha: ${today.full()}")
    appendLine("Modo: ${settings.mode.label}")
    settings.birthYear?.let { appendLine("Año de nacimiento: $it") }
    appendLine("Datos registrados por la propia persona. No es un diagnóstico.")
    appendLine()
    appendLine("RESUMEN")
    f?.averageCycle?.let { appendLine("Ciclo medio: ${it.clean()} días") }
    f?.averagePeriod?.let { appendLine("Regla media: ${it.clean()} días") }
    f?.variability?.let { appendLine("Variabilidad: ±${it.clean()} días") }
    appendLine()
    appendLine("HISTORIAL (inicio; días de regla; duración del ciclo)")
    rows.asReversed().forEach { appendLine("${it.start.full()}; ${it.periodDays}; ${it.length ?: "en curso"}") }
    appendLine()
    appendLine("SÍNTOMAS MÁS FRECUENTES POR FASE (fases estimadas)")
    byPhase.entries.sortedBy { it.key }.forEach { (phase, top) ->
        appendLine("${phase.label}: " + top.joinToString { "${it.first} (${it.second})" })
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
