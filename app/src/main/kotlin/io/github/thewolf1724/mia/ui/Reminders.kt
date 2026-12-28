package io.github.thewolf1724.mia.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.thewolf1724.mia.core.CustomReminder
import io.github.thewolf1724.mia.core.Settings
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle

private fun dayName(d: Int) = DayOfWeek.of(d).getDisplayName(TextStyle.SHORT, ES)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RemindersScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val repo = rememberRepo()
    val settings by repo.settings.collectAsStateWithLifecycle(null)
    val reminders by repo.customReminders.collectAsStateWithLifecycle(emptyList())
    // Hora que se está eligiendo: valor inicial y qué hacer con ella.
    var time by remember { mutableStateOf<Pair<Int, (Int) -> Unit>?>(null) }
    var editing by remember { mutableStateOf<CustomReminder?>(null) }
    var deleting by remember { mutableStateOf<CustomReminder?>(null) }
    fun update(change: (Settings) -> Settings) = context.write { updateSettings(change) }

    Page("Recordatorios", onBack) {
        val s = settings ?: return@Page
        PermissionCards()
        Section("🩸 Regla") {
            SwitchRow("Avisos de regla", s.periodReminders, "Insiste hasta que la registres") { on -> update { it.copy(periodReminders = on) } }
            if (s.periodReminders) {
                OptionalStepper("Avisar antes", s.periodEarlyDays, 0..7, 2, "días", "0 días") { v -> update { it.copy(periodEarlyDays = v ?: 0) } }
                Text("Horas en que se insiste")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    s.periodReminderTimes.sorted().forEach { t ->
                        InputChip(
                            selected = false,
                            onClick = {
                                time = t to { new -> update { it.copy(periodReminderTimes = (it.periodReminderTimes - t + new).distinct().sorted()) } }
                            },
                            label = { Text(hhmm(t)) },
                            trailingIcon = if (s.periodReminderTimes.size > 1) {
                                {
                                    IconButton({ update { it.copy(periodReminderTimes = it.periodReminderTimes - t) } }, Modifier.size(24.dp)) {
                                        Icon(Icons.Filled.Close, "Quitar ${hhmm(t)}", Modifier.size(16.dp))
                                    }
                                }
                            } else null,
                        )
                    }
                    AssistChip(
                        { time = 720 to { new -> update { it.copy(periodReminderTimes = (it.periodReminderTimes + new).distinct().sorted()) } } },
                        { Text("Añadir hora") },
                    )
                }
                val until = s.periodSnoozedUntil?.takeIf { !it.isBefore(LocalDate.now()) }
                if (until != null) {
                    Text("En pausa hasta el ${until.short()}")
                    TextButton({ update { it.copy(periodSnoozedUntil = null) } }) { Text("Reanudar") }
                } else {
                    TextButton({ update { it.copy(periodSnoozedUntil = LocalDate.now().plusDays(2)) } }) { Text("Pausar 3 días") }
                }
            }
        }
        Section("Otros avisos") {
            SwitchRow("📝 Registro diario", s.dailyReminder) { on -> update { it.copy(dailyReminder = on) } }
            if (s.dailyReminder) TextButton({ time = s.dailyReminderTime to { t -> update { it.copy(dailyReminderTime = t) } } }) {
                Text("Hora: ${hhmm(s.dailyReminderTime)}")
            }
            SwitchRow("🌱 Ventana fértil", s.fertileReminder, FERTILE_WARNING) { on -> update { it.copy(fertileReminder = on) } }
            SwitchRow(
                "Texto discreto", s.discreetNotifications || s.lockEnabled,
                if (s.lockEnabled) "Siempre activo mientras MIA esté bloqueada con huella o PIN" else "No muestra datos íntimos en la notificación",
            ) { on ->
                update { it.copy(discreetNotifications = on) }
            }
        }
        Section("Mis recordatorios") {
            if (reminders.isEmpty()) Text("Crea los tuyos: píldora, vitaminas, cita médica…")
            reminders.sortedBy { it.hour * 60 + it.minute }.forEach { r ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${hhmm(r.hour * 60 + r.minute)} · ${r.title}")
                        Text(
                            if (r.daysOfWeek.size == 7) "Todos los días" else r.daysOfWeek.sorted().joinToString { dayName(it) },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Switch(
                        r.enabled, { on -> context.write { saveReminder(r.copy(enabled = on)) } },
                        Modifier.semantics { contentDescription = "Activar ${r.title}" },
                    )
                    IconButton({ editing = r }) { Icon(Icons.Filled.Edit, "Editar ${r.title}") }
                    IconButton({ deleting = r }) { Icon(Icons.Filled.Delete, "Borrar ${r.title}") }
                }
            }
            Button({ editing = CustomReminder(0, "", 9, 0) }) { Text("➕ Nuevo recordatorio") }
        }
    }

    editing?.let { original ->
        var r by remember(original) { mutableStateOf(original) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (original.id == 0L) "Nuevo recordatorio" else "Editar recordatorio") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(r.title, { r = r.copy(title = it.take(60)) }, label = { Text("Texto") }, singleLine = true)
                    OutlinedButton({ time = r.hour * 60 + r.minute to { t -> r = r.copy(hour = t / 60, minute = t % 60) } }) {
                        Text("Hora: ${hhmm(r.hour * 60 + r.minute)}")
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (1..7).forEach { d ->
                            FilterChip(d in r.daysOfWeek, { r = r.copy(daysOfWeek = if (d in r.daysOfWeek) r.daysOfWeek - d else r.daysOfWeek + d) }, { Text(dayName(d)) })
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    { val saved = r.copy(title = r.title.trim()); context.write { saveReminder(saved) }; editing = null },
                    enabled = r.title.isNotBlank() && r.daysOfWeek.isNotEmpty(),
                ) { Text("Guardar") }
            },
            dismissButton = { TextButton({ editing = null }) { Text("Cancelar") } },
        )
    }
    time?.let { (initial, pick) -> TimeDialog(initial, { time = null }, pick) }
    deleting?.let { r ->
        ConfirmDialog("¿Borrar recordatorio?", r.title, "Borrar", { deleting = null }) { context.write { deleteReminder(r.id) } }
    }
}
