package io.github.thewolf1724.mia.ui

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import java.time.temporal.ChronoUnit
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.thewolf1724.mia.ui.icons.MiaIcons
import io.github.thewolf1724.mia.ui.icons.IconRefs
import io.github.thewolf1724.mia.core.Settings
import io.github.thewolf1724.mia.core.forecast
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val monthFmt = DateTimeFormatter.ofPattern("LLLL yyyy", ES)
private const val PAGES = 1200
private const val HOME = 1000 // página del mes actual: se puede ir unos 83 años atrás y 16 adelante

private data class Marks(val period: Boolean, val predicted: Boolean, val fertile: Boolean, val ovulation: Boolean, val logged: Boolean) {
    fun words() = listOfNotNull(
        "regla".takeIf { period }, "regla prevista".takeIf { predicted }, "ventana fértil estimada".takeIf { fertile },
        "ovulación estimada".takeIf { ovulation }, "con registros".takeIf { logged },
    ).joinToString(", ")
}

@Composable
fun CalendarScreen(today: LocalDate, onOpen: (LocalDate) -> Unit) {
    val context = LocalContext.current
    val repo = rememberRepo()
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(HOME) { PAGES }
    var editing by rememberSaveable { mutableStateOf(false) }
    var selectedDay by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    val selected = LocalDate.ofEpochDay(selectedDay)
    val month = YearMonth.from(today).plusMonths((pager.currentPage - HOME).toLong())
    val periodDays by repo.periodDays.collectAsStateWithLifecycle(emptySet())
    val settings by repo.settings.collectAsStateWithLifecycle(Settings())
    val forecastFlow = remember(today) { repo.forecast(today) }
    val forecast by forecastFlow.collectAsStateWithLifecycle(null)
    val categories by repo.categories.collectAsStateWithLifecycle(emptyList())
    val options by repo.options.collectAsStateWithLifecycle(emptyList())
    // Registros de los meses visibles (±1 para el deslizamiento).
    val entriesFlow = remember(month) { repo.entries(month.minusMonths(1).atDay(1), month.plusMonths(1).atEndOfMonth()) }
    val entries by entriesFlow.collectAsStateWithLifecycle(emptyList())
    val logged = entries.map { it.date }.toSet()
    val dayFlow = remember(selectedDay) { repo.entries(selected, selected) }
    val dayEntries by dayFlow.collectAsStateWithLifecycle(emptyList())

    fun marks(d: LocalDate): Marks {
        val upcoming = forecast?.upcoming.orEmpty()
        val period = d in periodDays
        val show = settings.showFertile
        return Marks(
            period,
            !period && d >= today && upcoming.any { d >= it.periodStart && d <= it.periodEnd },
            show && !period && (forecast?.currentFertile?.contains(d) == true || upcoming.any { it.fertile?.contains(d) == true }),
            show && (forecast?.currentOvulation == d || upcoming.any { it.ovulation == d }),
            d in logged,
        )
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
        PageHeader("Calendario", actions = {
            if (pager.currentPage != HOME || selected != today) TextButton({
                scope.launch { pager.animateScrollToPage(HOME) }; selectedDay = today.toEpochDay()
            }) { Text("Hoy") }
        })
        Column(Modifier.padding(horizontal = Gutter), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(month.format(monthFmt).replaceFirstChar { it.uppercase() }, Modifier.weight(1f).padding(start = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.titleLarge)
                IconButton({ scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Mes anterior")
                }
                IconButton({ scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Mes siguiente")
                }
            }
            Legend(settings.showFertile)
            if (editing) Surface(shape = MaterialTheme.shapes.medium, color = LocalCycleColors.current.periodSoft,
                contentColor = LocalCycleColors.current.onPeriodSoft) {
                Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.TouchApp, null, Modifier.size(20.dp))
                    Text("Toca los días para marcar o quitar la regla", Modifier.weight(1f).padding(horizontal = 10.dp),
                        style = MaterialTheme.typography.bodyMedium)
                    TextButton({ editing = false }) { Text("Hecho") }
                }
            }
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Column(Modifier.padding(8.dp)) {
                    Row(Modifier.padding(vertical = 6.dp)) {
                        listOf("L", "M", "X", "J", "V", "S", "D").forEach {
                            Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    HorizontalPager(pager, Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, beyondViewportPageCount = 0) { page ->
                        val m = YearMonth.from(today).plusMonths((page - HOME).toLong())
                        MonthGrid(m) { day ->
                            val enabled = !editing || day <= today
                            DayCell(day, marks(day), day == today, !editing && day == selected, enabled) {
                                if (editing) {
                                    val on = day !in periodDays
                                    context.write { setPeriodDay(day, on) }
                                } else selectedDay = day.toEpochDay()
                            }
                        }
                    }
                }
            }
            if (!editing) OutlinedButton({ editing = true }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Icon(MiaIcons.vector("flow"), null, Modifier.size(18.dp), LocalCycleColors.current.period)
                Spacer(Modifier.width(8.dp))
                Text("Editar días de regla")
            }
            if (!editing) PastPeriod(today)
            if (!editing) DayPanel(selected, today, marks(selected), dayEntries.filter { it.date == selected }.mapNotNull { e ->
                val c = categories.firstOrNull { it.id == e.categoryId } ?: return@mapNotNull null
                e.optionId?.let { id -> options.firstOrNull { it.id == id }?.name }
                    ?: e.value?.let { "${c.name}: ${it.clean()} ${c.unit}".trim() }
                    ?: e.text?.let { "${c.name}" }
            }, onOpen)
        }
    }
}

/** Apunta de una vez una regla antigua, del primer al último día: nada se supone. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PastPeriod(today: LocalDate) {
    val context = LocalContext.current
    var open by rememberSaveable { mutableStateOf(false) }
    TextButton({ open = true }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Añadir una regla anterior") }
    if (!open) return
    val state = rememberDateRangePickerState(selectableDates = object : SelectableDates {
        override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= today.utcMillis()
        override fun isSelectableYear(year: Int) = year <= today.year
    })
    val start = state.selectedStartDateMillis?.let { LocalDate.ofEpochDay(it / 86_400_000) }
    val end = state.selectedEndDateMillis?.let { LocalDate.ofEpochDay(it / 86_400_000) } ?: start
    val days = if (start != null && end != null) ChronoUnit.DAYS.between(start, end).toInt() + 1 else 0
    DatePickerDialog(
        onDismissRequest = { open = false },
        confirmButton = {
            TextButton({
                open = false
                context.write { (0 until days).forEach { setPeriodDay(start!!.plusDays(it.toLong()), true) } }
                context.toast(if (days == 1) "Apuntado 1 día de regla" else "Apuntados $days días de regla")
            }, enabled = days in 1..14) { Text("Apuntar") }
        },
        dismissButton = { TextButton({ open = false }) { Text("Cancelar") } },
    ) {
        DateRangePicker(state, Modifier.weight(1f),
            title = {
                Text(if (days > 14) "Como mucho 14 días: revisa las fechas" else "Primer y último día de esa regla",
                    Modifier.padding(start = 24.dp, top = 16.dp),
                    color = if (days > 14) MaterialTheme.colorScheme.error else Color.Unspecified)
            })
    }
}

@Composable
private fun MonthGrid(month: YearMonth, cell: @Composable (LocalDate) -> Unit) {
    val blanks = month.atDay(1).dayOfWeek.value - 1
    val cells = List<LocalDate?>(blanks) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
    // Siempre 6 filas: la altura no salta al cambiar de mes.
    val padded = cells + List(42 - cells.size) { null }
    Column {
        padded.chunked(7).forEach { week ->
            Row {
                week.forEach { day ->
                    Box(Modifier.weight(1f).aspectRatio(1.05f), Alignment.Center) { if (day != null) cell(day) }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend(showFertile: Boolean) {
    val c = LocalCycleColors.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(horizontal = 4.dp)) {
        LegendDot(c.period, "Regla")
        LegendDot(c.period, "Prevista") { Box(Modifier.size(12.dp).dashed(c.period, 1.5f)) }
        if (showFertile) {
            LegendDot(c.fertile, "Fértil (est.)") { Box(Modifier.size(12.dp).clip(CircleShape).background(c.fertile).border(1.dp, c.fertileStrong, CircleShape)) }
            LegendDot(c.ovulation, "Ovulación (est.)") { Box(Modifier.size(12.dp).border(2.5.dp, c.ovulation, CircleShape)) }
        }
        LegendDot(MaterialTheme.colorScheme.primary, "Con registros") {
            Box(Modifier.size(12.dp), Alignment.Center) { Box(Modifier.size(5.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary)) }
        }
    }
}

private fun Modifier.dashed(color: Color, width: Float = 2f) = drawBehind {
    val w = width.dp.toPx()
    drawCircle(color, (size.minDimension - w) / 2, style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))))
}

@Composable
private fun DayCell(day: LocalDate, m: Marks, isToday: Boolean, selected: Boolean, enabled: Boolean, onTap: () -> Unit) {
    val colors = LocalCycleColors.current
    val scheme = MaterialTheme.colorScheme
    val description = listOf(day.weekday(), if (isToday) "hoy" else "", m.words(), if (selected) "seleccionado" else "")
        .filter { it.isNotEmpty() }.joinToString(", ")
    Box(
        Modifier.fillMaxSize().padding(2.dp).clip(MaterialTheme.shapes.small)
            .background(if (selected) scheme.primaryContainer.copy(alpha = 0.55f) else Color.Transparent)
            .then(if (selected) Modifier.border(1.5.dp, scheme.primary, MaterialTheme.shapes.small) else Modifier)
            .clickable(enabled, onClick = onTap)
            .clearAndSetSemantics { contentDescription = description; if (enabled) onClick { onTap(); true } },
        Alignment.Center,
    ) {
        var circle = Modifier.fillMaxSize(0.8f).aspectRatio(1f).clip(CircleShape)
        circle = when {
            m.period -> circle.background(colors.period)
            m.predicted -> circle.background(colors.periodSoft).dashed(colors.period)
            m.fertile -> circle.background(colors.fertile).border(1.5.dp, colors.fertileStrong, CircleShape)
            else -> circle
        }
        if (m.ovulation) circle = circle.border(2.5.dp, colors.ovulation, CircleShape)
        else if (isToday && !m.period) circle = circle.border(2.dp, scheme.onSurface, CircleShape)
        Box(circle, Alignment.Center) {
            Text(
                day.dayOfMonth.toString(),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isToday || m.period) FontWeight.ExtraBold else FontWeight.Medium,
                color = when {
                    m.period -> colors.onPeriod
                    m.predicted -> colors.onPeriodSoft
                    m.fertile -> colors.onFertile
                    else -> scheme.onSurface.copy(alpha = if (enabled) 1f else 0.38f)
                },
            )
        }
        // Hoy se distingue también con regla u ovulación.
        if (isToday) Box(Modifier.align(Alignment.TopCenter).width(14.dp).height(3.dp).clip(CircleShape).background(scheme.onSurface))
        if (m.logged) Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 1.dp).size(5.dp).clip(CircleShape)
                .background(if (selected) scheme.onPrimaryContainer else scheme.primary),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayPanel(day: LocalDate, today: LocalDate, m: Marks, summary: List<String>, onOpen: (LocalDate) -> Unit) {
    val c = LocalCycleColors.current
    Section(day.weekday()) {
        val tags = buildList {
            if (m.period) add(Triple("Regla", c.period, c.onPeriod))
            if (m.predicted) add(Triple("Regla prevista", c.periodSoft, c.onPeriodSoft))
            if (m.fertile) add(Triple("Ventana fértil estimada", c.fertile, c.onFertile))
            if (m.ovulation) add(Triple("Ovulación estimada", c.fertile, c.onFertile))
        }
        if (tags.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            tags.forEach { (t, bg, fg) ->
                Surface(shape = CircleShape, color = bg, contentColor = fg) {
                    Text(t, Modifier.padding(horizontal = 12.dp, vertical = 6.dp), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        if (summary.isNotEmpty()) Text(summary.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
        else if (tags.isEmpty()) Text(if (day <= today) "Nada registrado este día." else "Sin previsiones para este día.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (m.fertile || m.ovulation || m.predicted) Disclaimer(FERTILE_WARNING)
        if (day <= today) FilledTonalButton({ onOpen(day) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Icon(if (summary.isEmpty()) Icons.Rounded.Add else Icons.Rounded.Edit, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (summary.isEmpty()) "Registrar este día" else "Ver o editar el registro")
        }
    }
}
