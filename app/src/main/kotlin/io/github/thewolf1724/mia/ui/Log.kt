package io.github.thewolf1724.mia.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.thewolf1724.mia.core.*
import java.text.Normalizer
import java.time.LocalDate

/** Para buscar sin distinguir mayúsculas ni tildes. */
private fun String.plain() = Normalizer.normalize(lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}"), "")

@Composable
fun LogScreen(date: LocalDate, today: LocalDate, onDate: (LocalDate) -> Unit, onEdit: () -> Unit) {
    val context = LocalContext.current
    val repo = rememberRepo()
    val categories by repo.categories.collectAsStateWithLifecycle(emptyList())
    val options by repo.options.collectAsStateWithLifecycle(emptyList())
    val periodDays by repo.periodDays.collectAsStateWithLifecycle(emptySet())
    // El par (fecha, datos) evita mostrar un instante los registros del día anterior.
    val loaded by produceState<Pair<LocalDate, List<Entry>>?>(null, date) {
        repo.entries(date, date).collect { value = date to it }
    }
    var query by rememberSaveable { mutableStateOf("") }
    var picking by rememberSaveable { mutableStateOf(false) }

    Page("Registro", actions = { TextButton(onEdit) { Text("Personalizar") } }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton({ onDate(date.minusDays(1)) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Día anterior") }
            TextButton({ picking = true }, Modifier.weight(1f)) {
                Text((if (date == today) "Hoy · " else "") + date.long(), textAlign = TextAlign.Center)
            }
            IconButton({ onDate(date.plusDays(1)) }, enabled = date < today) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Día siguiente")
            }
        }
        OutlinedTextField(
            query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Buscar") }, leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = { if (query.isNotEmpty()) IconButton({ query = "" }) { Icon(Icons.Filled.Close, "Borrar búsqueda") } },
        )
        val inPeriod = date in periodDays
        Section { SwitchRow("🩸 Regla este día", inPeriod) { on -> context.write { setPeriodDay(date, on) } } }

        val entries = loaded?.takeIf { it.first == date }?.second ?: return@Page
        val q = query.trim().plain()
        var shown = 0
        categories.filter { !it.hidden }.sortedBy { it.position }.forEach { category ->
            val all = options.filter { it.categoryId == category.id && !it.hidden }
            val matchesName = category.name.plain().contains(q)
            val visible = if (matchesName) all else all.filter { it.name.plain().contains(q) }
            if (matchesName || visible.isNotEmpty()) {
                shown++
                key(date, category.id) {
                    Section("${category.emoji} ${category.name}") {
                        val own = entries.filter { it.categoryId == category.id }
                        when (category.kind) {
                            Kind.CHIPS -> Chips(date, category, visible, own)
                            Kind.NUMBER -> NumberField(date, category, own.firstOrNull()?.value)
                            Kind.COUNTER -> Counter(date, category, own.firstOrNull()?.value ?: 0.0)
                            Kind.TEXT -> Note(date, category, own.firstOrNull()?.text.orEmpty())
                        }
                    }
                }
            }
        }
        if (shown == 0 && q.isNotEmpty()) Text("No hay nada que coincida. Puedes crearlo en «Personalizar».")
        OutlinedButton(onEdit, Modifier.fillMaxWidth()) { Text("➕ Crear o cambiar categorías") }
    }
    if (picking) DateDialog(date, { picking = false }, onDate)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chips(date: LocalDate, category: Category, options: List<Option>, entries: List<Entry>) {
    val context = LocalContext.current
    if (options.isEmpty()) Text("Sin opciones todavía.")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            val entry = entries.firstOrNull { it.optionId == option.id }
            val level = entry?.intensity ?: 0
            FilterChip(
                selected = entry != null,
                onClick = {
                    context.write {
                        if (entry != null) removeEntry(date, category.id, option.id)
                        else saveEntry(Entry(date, category.id, option.id))
                    }
                },
                label = { Text("${option.emoji} ${option.name}" + if (level > 0) " ${"•".repeat(level)}" else "") },
            )
        }
    }
    val selected = options.mapNotNull { o -> entries.firstOrNull { it.optionId == o.id }?.let { o to it } }
    if (selected.isNotEmpty()) Text("Intensidad (opcional)", style = MaterialTheme.typography.labelLarge)
    selected.forEach { (option, entry) ->
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.Center) {
            Text(option.name, Modifier.align(Alignment.CenterVertically).widthIn(min = 96.dp))
            listOf(1 to "Leve", 2 to "Media", 3 to "Fuerte").forEach { (n, name) ->
                FilterChip(
                    selected = entry.intensity == n,
                    onClick = { context.write { saveEntry(entry.copy(intensity = if (entry.intensity == n) 0 else n)) } },
                    label = { Text(name) },
                    modifier = Modifier.semantics { contentDescription = "${option.name}, intensidad $name" },
                )
            }
        }
    }
}

@Composable
private fun NumberField(date: LocalDate, category: Category, stored: Double?) {
    val context = LocalContext.current
    // remember (no rememberSaveable): los datos de salud no van al estado guardado de la actividad; se releen de la base.
    var text by remember { mutableStateOf(stored?.clean().orEmpty()) }
    val limits = when (category.key) {
        Keys.TEMPERATURE -> 34.0..42.0
        Keys.WEIGHT -> 20.0..400.0
        else -> -1_000_000.0..1_000_000.0
    }
    val number = text.replace(',', '.').toDoubleOrNull()
    val error = text.isNotBlank() && (number == null || number !in limits)
    OutlinedTextField(
        text,
        { new ->
            text = new.take(10)
            val v = text.replace(',', '.').toDoubleOrNull()
            context.write {
                if (text.isBlank()) removeEntry(date, category.id, null)
                else if (v != null && v in limits) saveEntry(Entry(date, category.id, value = v))
            }
        },
        Modifier.fillMaxWidth(), singleLine = true, isError = error,
        label = { Text(category.name) }, suffix = { Text(category.unit) },
        supportingText = if (error) { { Text("Valor no válido: no se guardará") } } else null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
}

@Composable
private fun Counter(date: LocalDate, category: Category, value: Double) {
    val context = LocalContext.current
    val step = when (category.unit.lowercase()) { "ml" -> 250.0; "l" -> 0.25; else -> 1.0 }
    fun set(v: Double) = context.write {
        if (v <= 0) removeEntry(date, category.id, null) else saveEntry(Entry(date, category.id, value = v))
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        FilledTonalIconButton({ set(value - step) }, enabled = value > 0) { Icon(Icons.Filled.Remove, "Quitar ${category.name}") }
        Text("${value.clean()} ${category.unit}", style = MaterialTheme.typography.headlineSmall)
        FilledTonalIconButton({ set(value + step) }) { Icon(Icons.Filled.Add, "Añadir ${category.name}") }
    }
}

@Composable
private fun Note(date: LocalDate, category: Category, stored: String) {
    val context = LocalContext.current
    var text by remember { mutableStateOf(stored) }
    OutlinedTextField(
        text,
        { new ->
            text = new.take(2000)
            val saved = text
            context.write(reschedule = false) {
                if (saved.isBlank()) removeEntry(date, category.id, null) else saveEntry(Entry(date, category.id, text = saved))
            }
        },
        Modifier.fillMaxWidth(), minLines = 3, label = { Text("Escribe lo que quieras") },
    )
}
