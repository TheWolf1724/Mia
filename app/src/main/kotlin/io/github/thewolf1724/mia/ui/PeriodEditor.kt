package io.github.thewolf1724.mia.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Meses hacia atrás que se pueden marcar. */
private const val MONTHS_BACK = 60
val periodMonthFormat = DateTimeFormatter.ofPattern("LLLL yyyy", Locale.forLanguageTag("es-ES"))

/** Calendario a pantalla completa para marcar reglas por tramos; nada se guarda hasta pulsar «Guardar». */
@Composable
fun PeriodEditor(at: LocalDate, today: LocalDate, onClose: () -> Unit) {
    val context = LocalContext.current
    val repo = rememberRepo()
    val stored by repo.periodDays.collectAsStateWithLifecycle(null)
    // Solo los cambios: así no se pisa nada que llegue mientras el calendario está abierto.
    var added by rememberSaveable { mutableStateOf(longArrayOf()) }
    var removed by rememberSaveable { mutableStateOf(longArrayOf()) }
    val saved = stored
    val plus = added.map(LocalDate::ofEpochDay).toSet()
    val minus = removed.map(LocalDate::ofEpochDay).toSet()
    val days = saved.orEmpty() + plus - minus

    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding()) {
                Text("Días de regla", Modifier.padding(start = Gutter, top = 16.dp, end = Gutter).semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall)
                Text("Toca el primer día y luego el último. Toca un día marcado para quitarlo.",
                    Modifier.padding(horizontal = Gutter, vertical = 6.dp), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Box(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) { WeekHeader() }
                HorizontalDivider()
                val first = YearMonth.from(today).minusMonths(MONTHS_BACK.toLong())
                val shown = ChronoUnit.MONTHS.between(first, YearMonth.from(at)).toInt().coerceIn(0, MONTHS_BACK)
                // El mes anterior queda arriba: una regla puede empezar en él.
                val list = rememberLazyListState((shown - 1).coerceAtLeast(0))
                LazyColumn(Modifier.weight(1f).padding(horizontal = 8.dp), list) {
                    items(MONTHS_BACK + 1) { i ->
                        val month = first.plusMonths(i.toLong())
                        Text(month.format(periodMonthFormat).replaceFirstChar { it.uppercase() },
                            Modifier.padding(start = 8.dp, top = 16.dp, bottom = 8.dp).semantics { heading() },
                            style = MaterialTheme.typography.titleMedium)
                        PeriodMonth(month, days, today, saved != null) { day ->
                            val next = togglePeriodDay(days, day, today)
                            added = (next - saved.orEmpty()).map { it.toEpochDay() }.toLongArray()
                            removed = (saved.orEmpty() - next).map { it.toEpochDay() }.toLongArray()
                        }
                    }
                }
                HorizontalDivider()
                Row(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClose, Modifier.weight(1f).heightIn(min = 52.dp)) { Text("Cancelar") }
                    Button(
                        {
                            val add = plus - saved.orEmpty()
                            val drop = minus.intersect(saved.orEmpty())
                            context.write {
                                add.sorted().forEach { setPeriodDay(it, true) }
                                drop.forEach { setPeriodDay(it, false) }
                            }
                            onClose()
                        },
                        Modifier.weight(1f).heightIn(min = 52.dp), enabled = added.isNotEmpty() || removed.isNotEmpty(),
                    ) { Text("Guardar") }
                }
            }
        }
    }
}

@Composable
fun WeekHeader() {
    Row {
        listOf("L", "M", "X", "J", "V", "S", "D").forEach {
            Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** Un mes con un círculo por día, que se marca al tocarlo. */
@Composable
fun PeriodMonth(month: YearMonth, days: Set<LocalDate>, today: LocalDate, enabled: Boolean, onTap: (LocalDate) -> Unit) {
    val cells = List<LocalDate?>(month.atDay(1).dayOfWeek.value - 1) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
    Column {
        cells.chunked(7).forEach { week ->
            Row {
                repeat(7) { column ->
                    Box(Modifier.weight(1f).heightIn(min = 52.dp), Alignment.Center) {
                        week.getOrNull(column)?.let { day -> Day(day, day in days, day == today, enabled && day <= today) { onTap(day) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun Day(day: LocalDate, marked: Boolean, isToday: Boolean, enabled: Boolean, onTap: () -> Unit) {
    val cycle = LocalCycleColors.current
    val scheme = MaterialTheme.colorScheme
    val description = day.weekday() + if (isToday) ", hoy" else ""
    Column(
        Modifier.fillMaxWidth().toggleable(marked, enabled = enabled, role = Role.Checkbox) { onTap() }
            .semantics(mergeDescendants = true) { contentDescription = description }.padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LimitedFontScale {
            Text(day.dayOfMonth.toString(), fontWeight = if (isToday) FontWeight.ExtraBold else FontWeight.Medium,
                color = scheme.onSurface.copy(alpha = if (enabled) 1f else 0.38f))
        }
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier.size(24.dp).clip(CircleShape).background(if (marked) cycle.period else Color.Transparent)
                .border(1.5.dp, if (marked) cycle.period else scheme.outline.copy(alpha = if (enabled) 1f else 0.3f), CircleShape),
            Alignment.Center,
        ) { if (marked) Icon(Icons.Rounded.Check, null, Modifier.size(16.dp), cycle.onPeriod) }
    }
}
