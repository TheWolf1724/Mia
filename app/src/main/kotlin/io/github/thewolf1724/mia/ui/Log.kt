package io.github.thewolf1724.mia.ui

import java.time.YearMonth
import kotlinx.coroutines.delay
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.thewolf1724.mia.ui.icons.MiaIcons
import io.github.thewolf1724.mia.ui.icons.IconRefs
import io.github.thewolf1724.mia.core.*
import io.github.thewolf1724.mia.data.Catalog
import java.text.Normalizer
import java.time.LocalDate

/** Para buscar sin distinguir mayúsculas ni tildes. */
private fun String.plain() = Normalizer.normalize(lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}"), "")

/** Niveles de flujo, de menos a más: se eligen como una escala (uno solo a la vez). */
private val FLOW_LEVELS = listOf("flow_spotting", "flow_light", "flow_medium", "flow_heavy", "flow_very_heavy")

/** Categorías donde la intensidad no tiene sentido (la regla ya es una escala; productos y tests no se gradúan). */
private val NO_INTENSITY = setOf(Keys.FLOW, "period_products", Keys.LH_TEST, Catalog.PREGNANCY_TEST)

/**
 * Registro del día como hoja a pantalla completa (se dibuja en la misma ventana: hereda FLAG_SECURE y el teclado).
 * Regla arriba, luego lo frecuente y después cada categoría plegable con su rejilla de opciones.
 */
@Composable
fun LogSheet(date: LocalDate, today: LocalDate, onDate: (LocalDate) -> Unit, onClose: () -> Unit, onEdit: () -> Unit) {
    val repo = rememberRepo()
    val categories by repo.categories.collectAsStateWithLifecycle(emptyList())
    val options by repo.options.collectAsStateWithLifecycle(emptyList())
    val periodDays by repo.periodDays.collectAsStateWithLifecycle(emptySet())
    // El par (fecha, datos) evita mostrar un instante los registros del día anterior.
    val loaded by produceState<Pair<LocalDate, List<Entry>>?>(null, date) {
        repo.entries(date, date).collect { value = date to it }
    }
    val historyFlow = remember(today) { repo.entries(today.minusDays(90), today) }
    val history by historyFlow.collectAsStateWithLifecycle(emptyList())
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var adding by remember { mutableStateOf<Category?>(null) }
    // Categorías abiertas: por defecto Síntomas y Ánimo; las que tienen datos se abren solas.
    var opened by rememberSaveable { mutableStateOf(setOf(Keys.SYMPTOMS, Keys.MOOD)) }
    var closed by rememberSaveable { mutableStateOf(setOf<String>()) }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        // Cabecera fija: cerrar · fecha con flechas · buscar · listo.
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClose) { Icon(Icons.Rounded.Close, "Cerrar registro") }
            IconButton({ onDate(date.minusDays(1)) }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Día anterior") }
            Column(
                Modifier.weight(1f).clip(MaterialTheme.shapes.small).clickable { picking = true }.padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(if (date == today) "Hoy" else if (date == today.minusDays(1)) "Ayer" else date.weekday().substringBefore(','),
                    style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                Text(date.short(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton({ onDate(date.plusDays(1)) }, enabled = date < today) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Día siguiente")
            }
            IconButton({ searching = !searching; if (!searching) query = "" }) {
                Icon(if (searching) Icons.Rounded.SearchOff else Icons.Rounded.Search, if (searching) "Cerrar búsqueda" else "Buscar")
            }
        }
        if (searching) OutlinedTextField(
            query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 4.dp), singleLine = true,
            placeholder = { Text("Buscar síntoma, ánimo…") }, leadingIcon = { Icon(Icons.Rounded.Search, null) },
            shape = CircleShape,
            trailingIcon = { if (query.isNotEmpty()) IconButton({ query = "" }) { Icon(Icons.Rounded.Close, "Borrar búsqueda") } },
        )

        val entries = loaded?.takeIf { it.first == date }?.second
        Box(Modifier.weight(1f)) {
            if (entries == null) {
                Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            } else Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Gutter).padding(top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val q = query.trim().plain()
                val visibleCats = categories.filter { !it.hidden }.sortedBy { it.position }
                val flow = visibleCats.firstOrNull { it.key == Keys.FLOW }
                if (q.isEmpty()) {
                    PeriodCard(date, today, periodDays, flow, options, entries)
                    val quick = quickOptions(history, categories, options, 8)
                    if (quick.isNotEmpty()) FrequentCard(date, quick, entries, history.any { it.optionId != null })
                }
                var shown = 0
                visibleCats.filter { q.isNotEmpty() || it.key != Keys.FLOW }.forEach { category ->
                    val all = options.filter { it.categoryId == category.id && !it.hidden }
                    val matchesName = category.name.plain().contains(q)
                    val visible = if (matchesName) all else all.filter { it.name.plain().contains(q) }
                    if (!matchesName && visible.isEmpty()) return@forEach
                    shown++
                    val own = entries.filter { it.categoryId == category.id }
                    val id = category.key.ifEmpty { "c${category.id}" }
                    val expanded = q.isNotEmpty() || (id !in closed && (id in opened || own.isNotEmpty()))
                    key(date, category.id) {
                        CategoryCard(category, own, visible, expanded, onToggle = {
                            if (expanded) { closed = closed + id; opened = opened - id } else { opened = opened + id; closed = closed - id }
                        }) {
                            when (category.kind) {
                                Kind.CHIPS -> OptionGrid(date, category, visible, own) { adding = category }
                                Kind.NUMBER -> NumberField(date, category, own.firstOrNull()?.value)
                                Kind.COUNTER -> Counter(date, category, own.firstOrNull()?.value ?: 0.0)
                                Kind.TEXT -> Note(date, category, own.firstOrNull()?.text.orEmpty())
                            }
                        }
                    }
                }
                if (shown == 0 && q.isNotEmpty()) Text("No hay nada que coincida. Puedes crearlo en «Personalizar».",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton(onEdit, Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Icon(Icons.Rounded.Tune, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Personalizar categorías")
                }
            }
        }
        // Botón siempre visible abajo.
        Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 2.dp) {
            Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Gutter, vertical = 12.dp)) {
                BigButton("Listo", icon = Icons.Rounded.Check, onClick = onClose)
            }
        }
    }
    if (picking) DateDialog(date, { picking = false }, onDate)
    adding?.let { c -> AddOptionDialog(c, onDismiss = { adding = null }) }
}

/** Regla: interruptor claro y escala de flujo con gotas, más coágulos aparte. */
@Composable
private fun PeriodCard(date: LocalDate, today: LocalDate, periodDays: Set<LocalDate>, flow: Category?, options: List<Option>, entries: List<Entry>) {
    val context = LocalContext.current
    val cycle = LocalCycleColors.current
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = cycle.periodSoft, contentColor = cycle.onPeriodSoft) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconBadge(MiaIcons.vector("flow"), cycle.period, cycle.onPeriod, 44.dp)
                Column(Modifier.weight(1f)) {
                    Text("Regla", style = MaterialTheme.typography.titleMedium)
                    Text("Toca el primer día y luego el último", style = MaterialTheme.typography.bodySmall)
                }
            }
            // Se abre por el mes del día que se está registrando.
            var shown by rememberSaveable(date) { mutableStateOf(YearMonth.from(date).toString()) }
            val month = YearMonth.parse(shown)
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface) {
                Column(Modifier.padding(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton({ shown = month.minusMonths(1).toString() }) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Mes anterior")
                        }
                        Text(month.format(periodMonthFormat).replaceFirstChar { it.uppercase() }, Modifier.weight(1f),
                            textAlign = TextAlign.Center, style = MaterialTheme.typography.titleSmall)
                        IconButton({ shown = month.plusMonths(1).toString() }, enabled = month < YearMonth.from(today)) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Mes siguiente")
                        }
                    }
                    WeekHeader()
                    PeriodMonth(month, periodDays, today, true) { day ->
                        val next = togglePeriodDay(periodDays, day, today)
                        context.write {
                            (next - periodDays).sorted().forEach { setPeriodDay(it, true) }
                            (periodDays - next).forEach { setPeriodDay(it, false) }
                        }
                    }
                }
            }
            if (flow == null) return@Column
            val flowOptions = options.filter { it.categoryId == flow.id && !it.hidden }
            val levels = FLOW_LEVELS.mapNotNull { k -> flowOptions.firstOrNull { it.key == k } }
            val extras = flowOptions.filter { it.key !in FLOW_LEVELS }
            val own = entries.filter { it.categoryId == flow.id }
            val chosen = levels.firstOrNull { o -> own.any { it.optionId == o.id } }
            Text("Cantidad el ${date.short()}" + (chosen?.let { " · ${it.name}" } ?: ": elige un nivel"), style = MaterialTheme.typography.labelLarge)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                levels.forEachIndexed { i, option ->
                    val selected = own.any { it.optionId == option.id }
                    FlowLevel(option, selected, Modifier.weight(1f)) {
                        context.write {
                            // Escala de un solo valor: al elegir un nivel se quitan los demás.
                            levels.filter { it.id != option.id && own.any { e -> e.optionId == it.id } }
                                .forEach { removeEntry(date, flow.id, it.id) }
                            if (selected) removeEntry(date, flow.id, option.id) else saveEntry(Entry(date, flow.id, option.id))
                        }
                    }
                }
            }
            if (levels.size > 1) Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                Text(levels.first().name, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
                Text(levels.last().name, style = MaterialTheme.typography.labelSmall)
            }
            if (extras.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                extras.forEach { option ->
                    val selected = own.any { it.optionId == option.id }
                    FilterChip(
                        selected, { context.write { if (selected) removeEntry(date, flow.id, option.id) else saveEntry(Entry(date, flow.id, option.id)) } },
                        { Text(option.name) },
                        leadingIcon = { Icon(option.icon, null, Modifier.size(18.dp)) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = cycle.period, selectedLabelColor = cycle.onPeriod,
                            labelColor = cycle.onPeriodSoft),
                    )
                }
            }
        }
    }
}

/** Un nivel de flujo con su icono graduado (manchado, gota cada vez más llena, gota con gotas). */
@Composable
private fun FlowLevel(option: Option, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val name = option.name
    val cycle = LocalCycleColors.current
    val fg = if (selected) cycle.onPeriod else cycle.period
    Column(
        modifier.clip(MaterialTheme.shapes.medium)
            .background(if (selected) cycle.period else MaterialTheme.colorScheme.surface.copy(alpha = 0.7f))
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = "Cantidad: $name" }
            .padding(vertical = 12.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(option.icon, null, Modifier.size(28.dp), fg)
    }
}

@Composable
private fun FrequentCard(date: LocalDate, quick: List<Pair<Category, Option>>, entries: List<Entry>, learned: Boolean) {
    val context = LocalContext.current
    Section(if (learned) "Lo que más usas" else "Para empezar", Icons.Rounded.Star) {
        byCategory(quick).forEach { (category, options) ->
            Text(category.name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { heading() })
            Grid(options) { option, width ->
                val selected = entries.any { it.categoryId == category.id && it.optionId == option.id }
                OptionBubble(option.icon, option.name, selected, category.tint(), width) {
                    context.write { if (selected) removeEntry(date, category.id, option.id) else saveEntry(Entry(date, category.id, option.id)) }
                }
            }
        }
    }
}

/** Rejilla de ancho fijo que se adapta al tamaño de letra y de pantalla. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Grid(items: List<T>, extra: (@Composable (Dp) -> Unit)? = null, cell: @Composable (T, Dp) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Con letra grande las celdas crecen para que los nombres no se partan a mitad de palabra.
        val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val columns = (maxWidth / (76.dp * (if (scale > 1.1f) scale * 0.95f else 1f))).toInt().coerceIn(3, 6)
        // Redondeo hacia abajo: si la suma pasa del ancho por una fracción, FlowRow salta de línea.
        val width = ((maxWidth / columns).value - 0.5f).toInt().dp
        FlowRow(Modifier.fillMaxWidth(), maxItemsInEachRow = columns) {
            items.forEach { cell(it, width) }
            extra?.invoke(width)
        }
    }
}

@Composable
private fun CategoryCard(
    category: Category, own: List<Entry>, options: List<Option>, expanded: Boolean, onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val summary = when (category.kind) {
        Kind.CHIPS -> own.mapNotNull { e -> options.firstOrNull { it.id == e.optionId }?.name }.joinToString(", ")
        Kind.NUMBER, Kind.COUNTER -> own.firstOrNull()?.value?.let { "${it.clean()} ${category.unit}".trim() }.orEmpty()
        Kind.TEXT -> own.firstOrNull()?.text?.take(60).orEmpty()
    }
    Surface(Modifier.fillMaxWidth().animateContentSize(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(onClickLabel = if (expanded) "Plegar" else "Desplegar", onClick = onToggle)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                CategoryBadge(category)
                Column(Modifier.weight(1f)) {
                    Text(category.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                    if (summary.isNotEmpty()) Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (own.isNotEmpty() && category.kind == Kind.CHIPS) Badge(containerColor = MaterialTheme.colorScheme.primary) { Text("${own.size}") }
                Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (expanded) Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
        }
    }
}

@Composable
private fun OptionGrid(date: LocalDate, category: Category, options: List<Option>, entries: List<Entry>, onAdd: () -> Unit) {
    val context = LocalContext.current
    val tint = category.tint()
    Grid(options, extra = { width -> AddBubble(width, onAdd) }) { option, width ->
        val entry = entries.firstOrNull { it.optionId == option.id }
        OptionBubble(option.icon, option.name, entry != null, tint, width, entry?.intensity ?: 0) {
            context.write {
                if (entry != null) removeEntry(date, category.id, option.id) else {
                    if (category.key == Keys.FLOW && option.key in FLOW_LEVELS) options
                        .filter { it.key in FLOW_LEVELS && it.id != option.id }
                        .forEach { removeEntry(date, category.id, it.id) }
                    saveEntry(Entry(date, category.id, option.id))
                }
            }
        }
    }
    if (category.key in NO_INTENSITY) return
    val selected = options.mapNotNull { o -> entries.firstOrNull { it.optionId == o.id }?.let { o to it } }
    if (selected.isEmpty()) return
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("¿Con qué intensidad? (opcional)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        selected.forEach { (option, entry) ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(option.icon, null, Modifier.size(20.dp), tint.second)
                    Text(option.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf(1 to "Leve", 2 to "Media", 3 to "Fuerte").forEachIndexed { i, (n, name) ->
                        SegmentedButton(
                            selected = entry.intensity == n,
                            onClick = { context.write { saveEntry(entry.copy(intensity = if (entry.intensity == n) 0 else n)) } },
                            shape = SegmentedButtonDefaults.itemShape(i, 3),
                            modifier = Modifier.semantics { contentDescription = "${option.name}, intensidad $name" },
                            label = { Text(name, maxLines = 1) },
                        )
                    }
                }
            }
        }
    }
}

/** Burbuja «Añadir»: crea una opción propia sin salir del registro. */
@Composable
private fun AddBubble(width: Dp, onClick: () -> Unit) {
    val outline = MaterialTheme.colorScheme.outline
    Column(
        Modifier.width(width).clip(MaterialTheme.shapes.medium).clickable(role = Role.Button, onClickLabel = "Añadir opción", onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(56.dp).padding(2.dp).drawBehind {
                drawCircle(outline, style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))))
            },
            Alignment.Center,
        ) { Icon(Icons.Rounded.Add, null, tint = MaterialTheme.colorScheme.primary) }
        Text("Añadir", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    }
}

/** Crear una opción propia dentro de una categoría (nombre + icono). */
@Composable
fun AddOptionDialog(category: Category, onDismiss: () -> Unit) {
    val context = LocalContext.current
    EditItemDialog("Nueva opción en ${category.name}", "", "x_star", onDismiss = onDismiss) { name, icon, _, _ ->
        context.write { saveOption(Option(0, category.id, name, icon)) }
    }
}

@Composable
private fun NumberField(date: LocalDate, category: Category, stored: Double?) {
    val context = LocalContext.current
    // remember (no rememberSaveable): los datos de salud no van al estado guardado de la actividad; se releen de la base.
    var text by rememberDraft(stored?.clean().orEmpty()) { new ->
        val v = new.replace(',', '.').toDoubleOrNull()
        context.write {
            if (new.isBlank()) removeEntry(date, category.id, null)
            else if (v != null && v in category.limits()) saveEntry(Entry(date, category.id, value = v))
        }
    }
    val limits = category.limits()
    val (step, start) = when (category.key) {
        Keys.TEMPERATURE -> 0.05 to 36.5
        Keys.WEIGHT -> 0.1 to 60.0
        "sleep_hours" -> 0.5 to 8.0
        else -> 1.0 to 0.0
    }
    fun commit(new: String) { text = new.take(10) }
    fun bump(sign: Int) {
        // Peso, temperatura y sueño no parten de una cifra inventada: hay que escribirla primero.
        val current = text.replace(',', '.').toDoubleOrNull() ?: if (start == 0.0) -sign * step else return
        val next = Math.round((current + sign * step) * 100.0) / 100.0
        if (next in limits) commit(next.clean())
    }
    val number = text.replace(',', '.').toDoubleOrNull()
    val error = text.isNotBlank() && (number == null || number !in limits)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalIconButton({ bump(-1) }, Modifier.size(48.dp)) { Icon(Icons.Rounded.Remove, "Bajar ${category.name}") }
        OutlinedTextField(
            text, ::commit, Modifier.weight(1f), singleLine = true, isError = error,
            label = { Text(category.name) }, suffix = { Text(category.unit) },
            supportingText = if (error) { { Text("Valor no válido: no se guardará") } } else null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = MaterialTheme.shapes.medium,
        )
        FilledTonalIconButton({ bump(1) }, Modifier.size(48.dp)) { Icon(Icons.Rounded.Add, "Subir ${category.name}") }
    }
}

private fun Category.limits() = when (key) {
    Keys.TEMPERATURE -> 34.0..42.0
    Keys.WEIGHT -> 20.0..400.0
    else -> -1_000_000.0..1_000_000.0
}

/**
 * Texto que se edita en pantalla: se guarda al dejar de teclear, al salir de la pantalla y al pausar la app.
 * Mientras no haya nada pendiente refleja lo guardado.
 */
@Composable
private fun rememberDraft(stored: String, save: (String) -> Unit): MutableState<String> {
    val draft = remember { mutableStateOf<String?>(null) }
    val saved = remember { mutableStateOf<String?>(null) }
    val latestSave by rememberUpdatedState(save)
    fun flush() {
        val d = draft.value ?: return
        if (d != saved.value) { saved.value = d; latestSave(d) }
    }
    LaunchedEffect(draft.value) { delay(400); flush() }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { flush() }
    DisposableEffect(Unit) { onDispose { flush() } }
    val current by rememberUpdatedState(stored)
    return remember {
        object : MutableState<String> {
            override var value: String
                get() = draft.value ?: current
                set(v) { draft.value = v }
            override fun component1() = value
            override fun component2(): (String) -> Unit = { value = it }
        }
    }
}

@Composable
private fun Counter(date: LocalDate, category: Category, value: Double) {
    val context = LocalContext.current
    val step = when (category.unit.lowercase()) { "ml" -> 250.0; "l" -> 0.25; else -> 1.0 }
    fun add(delta: Double) = context.write { addToCounter(date, category.id, delta) }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Stepper("${value.clean()} ${category.unit}".trim(), category.name, canMinus = value > 0, big = true,
            onMinus = { add(-step) }, onPlus = { add(step) })
        if (step == 1.0 && value in 1.0..12.0) Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            repeat(value.toInt()) { Icon(category.icon, null, Modifier.size(18.dp), MaterialTheme.colorScheme.primary) }
        }
    }
}

@Composable
private fun Note(date: LocalDate, category: Category, stored: String) {
    val context = LocalContext.current
    var text by rememberDraft(stored) { new ->
        context.write(reschedule = false) {
            if (new.isBlank()) removeEntry(date, category.id, null) else saveEntry(Entry(date, category.id, text = new))
        }
    }
    OutlinedTextField(
        text, { text = it.take(2000) },
        Modifier.fillMaxWidth(), minLines = 3, placeholder = { Text("Escribe lo que quieras") }, shape = MaterialTheme.shapes.medium,
    )
}

/**
 * Diálogo de nombre + icono (y tipo/unidad si se crea una categoría). [icon] es el id del icono actual;
 * onSave recibe el valor que se guarda en la base ("mia:<id>").
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditItemDialog(
    title: String, name: String, icon: String, kind: Kind? = null, unit: String = "", chooseKind: Boolean = false,
    onDismiss: () -> Unit, onSave: (String, String, Kind, String) -> Unit,
) {
    var n by remember { mutableStateOf(name) }
    var e by remember { mutableStateOf(icon) }
    var k by remember { mutableStateOf(kind ?: Kind.CHIPS) }
    var u by remember { mutableStateOf(unit) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        Modifier.size(56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer)
                            .semantics { contentDescription = "Icono elegido: ${MiaIcons.label(e)}" },
                        Alignment.Center,
                    ) { Icon(MiaIcons.vector(e), null, Modifier.size(30.dp), MaterialTheme.colorScheme.onPrimaryContainer) }
                    OutlinedTextField(n, { n = it.take(40) }, Modifier.weight(1f), label = { Text("Nombre") }, singleLine = true)
                }
                if (chooseKind) {
                    Text("Tipo", style = MaterialTheme.typography.labelLarge)
                    Column(Modifier.clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                        Kind.entries.forEach { option ->
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(k == option, role = Role.RadioButton) {
                                    // Si aún lleva el icono genérico del tipo anterior, pasa al del nuevo tipo.
                                    if (e == IconRefs.genericFor(k)) e = IconRefs.genericFor(option)
                                    k = option
                                }.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(k == option, null)
                                Text(option.label, Modifier.padding(start = 12.dp))
                            }
                        }
                    }
                }
                if (kind != null && (k == Kind.NUMBER || k == Kind.COUNTER)) {
                    OutlinedTextField(u, { u = it.take(10) }, Modifier.fillMaxWidth(), label = { Text("Unidad (opcional)") }, singleLine = true)
                }
                Text("Icono", style = MaterialTheme.typography.labelLarge)
                IconGallery(e) { e = it }
            }
        },
        confirmButton = {
            Button({ onSave(n.trim(), IconRefs.encode(e), k, u.trim()); onDismiss() }, enabled = n.isNotBlank()) { Text("Guardar") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } },
    )
}

/** Galería de iconos propios: generales y los de cada categoría, en grupos con título. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IconGallery(selected: String, onPick: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        IconRefs.gallery.forEach { (group, ids) ->
            Text(group, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                ids.forEach { id ->
                    val on = id == selected
                    Box(
                        Modifier.size(48.dp).clip(CircleShape)
                            .background(if (on) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                            .then(if (on) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier)
                            .selectable(on, role = Role.RadioButton) { onPick(id) }
                            .semantics { contentDescription = MiaIcons.label(id) },
                        Alignment.Center,
                    ) {
                        Icon(MiaIcons.vector(id), null, Modifier.size(26.dp),
                            if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

val Kind.label get() = when (this) {
    Kind.CHIPS -> "Opciones para marcar"
    Kind.NUMBER -> "Un número"
    Kind.COUNTER -> "Contador"
    Kind.TEXT -> "Texto libre"
}
