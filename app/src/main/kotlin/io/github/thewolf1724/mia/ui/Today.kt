package io.github.thewolf1724.mia.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.thewolf1724.mia.core.Entry
import io.github.thewolf1724.mia.core.Keys
import io.github.thewolf1724.mia.core.Kind
import io.github.thewolf1724.mia.core.Settings
import io.github.thewolf1724.mia.core.Outlook
import io.github.thewolf1724.mia.core.outlook
import io.github.thewolf1724.mia.engine.Forecast
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TodayScreen(today: LocalDate, onLog: () -> Unit, onReminders: () -> Unit) {
    val context = LocalContext.current
    val repo = rememberRepo()
    val outlookFlow = remember(today) { repo.outlook(today) }
    val outlook by outlookFlow.collectAsStateWithLifecycle(null)
    val forecast = outlook?.forecast
    val settings by repo.settings.collectAsStateWithLifecycle(Settings())
    val periodDays by repo.periodDays.collectAsStateWithLifecycle(emptySet())
    val categories by repo.categories.collectAsStateWithLifecycle(emptyList())
    val options by repo.options.collectAsStateWithLifecycle(emptyList())
    val entriesFlow = remember(today) { repo.entries(today, today) }
    val entries by entriesFlow.collectAsStateWithLifecycle(emptyList())
    var why by rememberSaveable { mutableStateOf(false) }

    Page("Hoy", actions = { IconButton(onReminders) { Icon(Icons.Filled.Notifications, "Recordatorios") } }) {
        Text(today.long(), style = MaterialTheme.typography.titleMedium)
        val f = forecast
        if (f == null) {
            CircularProgressIndicator()
        } else {
            Hero(outlook!!, today, today in periodDays, periodDays, settings)
            FertileCard(f, today, settings)
            f.notices.forEach { notice ->
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Text("ℹ️ $notice", Modifier.padding(16.dp))
                }
            }
        }

        Section("Registro rápido") {
            val inPeriod = today in periodDays
            FilterChip(
                selected = inPeriod,
                onClick = { context.write { setPeriodDay(today, !inPeriod) } },
                label = { Text(if (inPeriod) "🩸 Hoy tengo la regla" else "🩸 Marcar regla hoy") },
            )
            categories.filter { !it.hidden && it.kind == Kind.CHIPS && (it.key == Keys.SYMPTOMS || it.key == Keys.MOOD) }
                .sortedBy { it.position }.forEach { category ->
                    Text("${category.emoji} ${category.name}", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        options.filter { it.categoryId == category.id && !it.hidden }.take(6).forEach { option ->
                            val selected = entries.any { it.categoryId == category.id && it.optionId == option.id }
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    context.write {
                                        if (selected) removeEntry(today, category.id, option.id)
                                        else saveEntry(Entry(today, category.id, option.id))
                                    }
                                },
                                label = { Text("${option.emoji} ${option.name}") },
                            )
                        }
                    }
                }
            Button(onLog, Modifier.fillMaxWidth()) { Text("Registrar todo lo de hoy") }
        }

        if (f != null) Section {
            TextButton({ why = !why }) { Text(if (why) "Ocultar el cálculo" else "¿Cómo se ha calculado?") }
            if (why) {
                Text(f.explanation)
                Text("Ciclos usados: ${f.cyclesUsed}")
                f.averageCycle?.let { Text("Ciclo medio: ${it.clean()} días") }
                f.variability?.let { Text("Variabilidad: ±${it.clean()} días") }
                f.upcoming.firstOrNull()?.let { Text("Margen del 95 %: ${it.range95.from.short()} – ${it.range95.to.short()}") }
            }
        }
    }
}

@Composable
private fun Hero(o: Outlook, today: LocalDate, inPeriod: Boolean, periodDays: Set<LocalDate>, settings: Settings) {
    val context = LocalContext.current
    val f = o.forecast
    val next = f.upcoming.firstOrNull()
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val until = next?.let { ChronoUnit.DAYS.between(today, it.periodStart) }
            val title = when {
                inPeriod -> "Día ${generateSequence(today) { it.minusDays(1) }.takeWhile { it in periodDays }.count()} de regla"
                f.daysLate > 0 -> "Retraso de ${days(f.daysLate.toLong())}"
                until == null -> settings.mode.label
                until > 1 -> "Regla en ${days(until)}"
                until == 1L -> "Regla mañana"
                until == 0L -> "Regla prevista hoy"
                else -> "Regla prevista"
            }
            Text(title, style = MaterialTheme.typography.displaySmall)
            f.cycleDay?.let { Text("Día $it del ciclo", style = MaterialTheme.typography.titleMedium) }
            if (o.daysLate > 0 && o.expectedPeriod != null) {
                // La misma fecha que usan los recordatorios: no se mueve con el retraso.
                Text("Fecha prevista: ${o.expectedPeriod.short()}")
            } else if (next != null) {
                Text("Fecha estimada: ${next.periodStart.short()}")
                Text("Margen probable (80 %): del ${next.range80.from.short()} al ${next.range80.to.short()}")
            } else {
                Text("Ahora mismo no hay fecha prevista. Marca tus días de regla para que MIA pueda estimarla.")
            }
            if (f.daysLate > 0) {
                Text("Un retraso puede tener muchas causas. Si te preocupa, haz un test o consulta a un profesional.")
                val snoozed = settings.periodSnoozedUntil?.let { !it.isBefore(today) } == true
                if (settings.periodReminders) TextButton(
                    { context.write { updateSettings { it.copy(periodSnoozedUntil = if (snoozed) null else today.plusDays(2)) } } },
                ) { Text(if (snoozed) "Volver a avisarme" else "No insistir en 3 días") }
            }
        }
    }
}

@Composable
private fun FertileCard(f: Forecast, today: LocalDate, settings: Settings) {
    if (!settings.showFertile) return
    // La ventana del ciclo en curso, o la siguiente si ya pasó.
    val window = f.currentFertile?.takeIf { !it.to.isBefore(today) }
        ?: f.upcoming.firstNotNullOfOrNull { c -> c.fertile?.takeIf { !it.to.isBefore(today) } } ?: return
    val ovulation = f.currentOvulation?.takeIf { it in window } ?: f.upcoming.mapNotNull { it.ovulation }.firstOrNull { it in window }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = LocalCycleColors.current.fertile, contentColor = LocalCycleColors.current.onFertile)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("🌱 Ventana fértil (estimación)", style = MaterialTheme.typography.titleMedium)
            Text(
                if (today in window) "Hoy estás dentro, hasta el ${window.to.short()}."
                else "Del ${window.from.short()} al ${window.to.short()}.",
            )
            ovulation?.let { Text("Ovulación estimada: ${it.short()}") }
            Text(FERTILE_WARNING, style = MaterialTheme.typography.bodySmall)
        }
    }
}
