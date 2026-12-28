package io.github.thewolf1724.mia.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.thewolf1724.mia.core.Settings
import io.github.thewolf1724.mia.core.forecast
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val monthFmt = DateTimeFormatter.ofPattern("LLLL yyyy", ES)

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
    var offset by rememberSaveable { mutableIntStateOf(0) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var selectedDay by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    val selected = LocalDate.ofEpochDay(selectedDay)
    val month = YearMonth.from(today).plusMonths(offset.toLong())
    val periodDays by repo.periodDays.collectAsStateWithLifecycle(emptySet())
    val settings by repo.settings.collectAsStateWithLifecycle(Settings())
    val forecastFlow = remember(today) { repo.forecast(today) }
    val forecast by forecastFlow.collectAsStateWithLifecycle(null)
    val entriesFlow = remember(month) { repo.entries(month.atDay(1), month.atEndOfMonth()) }
    val entries by entriesFlow.collectAsStateWithLifecycle(emptyList())
    val logged = entries.map { it.date }.toSet()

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

    Page("Calendario") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton({ offset-- }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Mes anterior") }
            Text(month.format(monthFmt).replaceFirstChar { it.uppercase() }, Modifier.weight(1f), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleLarge)
            IconButton({ offset++ }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Mes siguiente") }
        }
        if (offset != 0) TextButton({ offset = 0; selectedDay = today.toEpochDay() }) { Text("Volver a hoy") }
        SwitchRow("Editar días de regla", editing, if (editing) "Toca los días para marcarlos o desmarcarlos" else null) { editing = it }

        Column {
            Row { listOf("L", "M", "X", "J", "V", "S", "D").forEach { Text(it, Modifier.weight(1f), textAlign = TextAlign.Center) } }
            val blanks = month.atDay(1).dayOfWeek.value - 1
            val cells = List<LocalDate?>(blanks) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
            cells.chunked(7).forEach { week ->
                Row {
                    week.forEach { day ->
                        Box(Modifier.weight(1f).aspectRatio(0.85f).padding(1.dp), Alignment.Center) {
                            if (day != null) {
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
                    repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }

        if (!editing) Section(selected.long()) {
            Text(marks(selected).words().ifEmpty { "Sin marcas" }.replaceFirstChar { it.uppercase() })
            if (marks(selected).fertile || marks(selected).ovulation) Text(FERTILE_WARNING, style = MaterialTheme.typography.bodySmall)
            if (selected <= today) Button({ onOpen(selected) }) { Text("Abrir registro de este día") }
        }

        val colors = LocalCycleColors.current
        Section("Leyenda") {
            Legend("Regla registrada") { Box(it.background(colors.period, CircleShape)) }
            Legend("Regla prevista (borde discontinuo)") { Box(it.dashed(colors.period)) }
            if (settings.showFertile) {
                Legend("Ventana fértil estimada") { Box(it.background(colors.fertile, CircleShape)) }
                Legend("Ovulación estimada (anillo)") { Box(it.border(BorderStroke(3.dp, colors.ovulation), CircleShape)) }
            }
            Text("•  Día con registros")
        }
    }
}

private fun Modifier.dashed(color: Color) = drawBehind {
    val width = 2.dp.toPx()
    drawCircle(
        color, (size.minDimension - width) / 2,
        style = Stroke(width, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
    )
}

@Composable
private fun Legend(text: String, swatch: @Composable (Modifier) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        swatch(Modifier.size(20.dp))
        Text(text)
    }
}

@Composable
private fun DayCell(day: LocalDate, m: Marks, isToday: Boolean, selected: Boolean, enabled: Boolean, onTap: () -> Unit) {
    val colors = LocalCycleColors.current
    var circle = Modifier.fillMaxWidth().aspectRatio(1f).clip(CircleShape)
    if (m.period) circle = circle.background(colors.period)
    else if (m.fertile) circle = circle.background(colors.fertile)
    if (m.predicted) circle = circle.dashed(colors.period)
    if (m.ovulation) circle = circle.border(3.dp, colors.ovulation, CircleShape)
    else if (selected) circle = circle.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
    val description = listOf(day.short(), if (isToday) "hoy" else "", m.words(), if (selected) "seleccionado" else "")
        .filter { it.isNotEmpty() }.joinToString(", ")
    Column(
        Modifier.fillMaxSize().clickable(enabled, onClick = onTap).clearAndSetSemantics {
            contentDescription = description
            if (enabled) onClick { onTap(); true }
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(circle, Alignment.Center) {
            Text(
                day.dayOfMonth.toString(),
                style = if (isToday) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyMedium,
                color = when {
                    m.period -> colors.onPeriod
                    m.fertile -> colors.onFertile
                    isToday -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.4f)
                },
            )
        }
        Text(if (m.logged) "•" else "", style = MaterialTheme.typography.labelSmall)
    }
}
