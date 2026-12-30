package io.github.thewolf1724.mia.ui

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.material.icons.rounded.Verified
import io.github.thewolf1724.mia.reminders.Reminders
import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.foundation.clickable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.thewolf1724.mia.ui.icons.MiaIcons
import io.github.thewolf1724.mia.ui.icons.IconRefs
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
        Section("¿Llegarán los avisos?", Icons.Rounded.Verified) {
            val tick by Reminders.changes.collectAsState()
            val next = remember(tick) { Reminders.next(context) }
            Text(next?.let { "Próximo aviso: ${it.toLocalDate().short()} a las ${hhmm(it.hour * 60 + it.minute)}" } ?: "No hay avisos programados.")
            Text("Algunos móviles cierran las apps para ahorrar batería. Si no llegan, quita a MIA el ahorro de batería.",
                style = MaterialTheme.typography.bodySmall)
            OutlinedButton({ Reminders.test(context, s.discreetNotifications || s.lockEnabled) }, Modifier.heightIn(min = 48.dp)) {
                Text("Probar un aviso")
            }
            TextButton({
                runCatching {
                    context.startActivity(Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }, Modifier.heightIn(min = 48.dp)) { Text("Ajustes de batería") }
        }
        Group("Regla") {
            SwitchRow("Avisos de regla", s.periodReminders, "Antes de la fecha y, si no la registras, insiste", MiaIcons.vector("flow")) { on ->
                update { it.copy(periodReminders = on) }
            }
            if (s.periodReminders) {
                RowDivider()
                OptionalStepper("Avisar antes", s.periodEarlyDays, 0..7, 2, "días", "0 días") { v -> update { it.copy(periodEarlyDays = v ?: 0) } }
                RowDivider()
                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Horas en que se insiste", style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        s.periodReminderTimes.sorted().forEach { t ->
                            InputChip(
                                selected = false,
                                onClick = {
                                    time = t to { new -> update { it.copy(periodReminderTimes = (it.periodReminderTimes - t + new).distinct().sorted()) } }
                                },
                                label = { Text(hhmm(t), style = MaterialTheme.typography.titleSmall) },
                                leadingIcon = { Icon(Icons.Rounded.Schedule, null, Modifier.size(18.dp)) },
                                trailingIcon = if (s.periodReminderTimes.size > 1) {
                                    {
                                        IconButton({ update { it.copy(periodReminderTimes = it.periodReminderTimes - t) } }, Modifier.size(28.dp)) {
                                            Icon(Icons.Rounded.Close, "Quitar ${hhmm(t)}", Modifier.size(16.dp))
                                        }
                                    }
                                } else null,
                            )
                        }
                        AssistChip(
                            { time = 720 to { new -> update { it.copy(periodReminderTimes = (it.periodReminderTimes + new).distinct().sorted()) } } },
                            { Text("Añadir hora") }, leadingIcon = { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)) },
                        )
                    }
                    val until = s.periodSnoozedUntil?.takeIf { !it.isBefore(LocalDate.now()) }
                    if (until != null) Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("En pausa hasta el ${until.short()}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        TextButton({ update { it.copy(periodSnoozedUntil = null) } }) { Text("Reanudar") }
                    } else TextButton({ update { it.copy(periodSnoozedUntil = LocalDate.now().plusDays(2)) } }) {
                        Icon(Icons.Rounded.Snooze, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Pausar 3 días")
                    }
                }
            }
        }
        Group("Otros avisos") {
            SwitchRow("Registro diario", s.dailyReminder, if (s.dailyReminder) "A las ${hhmm(s.dailyReminderTime)}" else "Un recordatorio para apuntar el día",
                Icons.Rounded.EditNote) { on -> update { it.copy(dailyReminder = on) } }
            if (s.dailyReminder) TextButton({ time = s.dailyReminderTime to { t -> update { it.copy(dailyReminderTime = t) } } },
                Modifier.padding(start = 72.dp)) { Text("Cambiar hora") }
            RowDivider()
            SwitchRow("Ventana fértil", s.fertileReminder, "Estimación: no es un anticonceptivo", Icons.Rounded.Spa) { on ->
                update { it.copy(fertileReminder = on) }
            }
            RowDivider()
            SwitchRow(
                "Notificaciones discretas", s.discreetNotifications || s.lockEnabled,
                if (s.lockEnabled) "Siempre activo mientras MIA esté bloqueada" else "No muestra datos íntimos en la notificación",
                Icons.Rounded.VisibilityOff,
            ) { on -> update { it.copy(discreetNotifications = on) } }
        }
        Group("Mis recordatorios") {
            if (reminders.isEmpty()) Text("Crea los tuyos: píldora, vitaminas, cita médica…", Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            reminders.sortedBy { it.hour * 60 + it.minute }.forEachIndexed { i, r ->
                if (i > 0) RowDivider()
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 68.dp).clickable { editing = r }.padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(hhmm(r.hour * 60 + r.minute), style = MaterialTheme.typography.headlineSmall,
                        color = if (r.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(Modifier.weight(1f)) {
                        Text(r.title, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                        Text(
                            if (r.daysOfWeek.size == 7) "Todos los días" else r.daysOfWeek.sorted().joinToString { dayName(it) },
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        r.enabled, { on -> context.write { saveReminder(r.copy(enabled = on)) } },
                        Modifier.semantics { contentDescription = "Activar ${r.title}" },
                    )
                    IconButton({ deleting = r }) { Icon(Icons.Rounded.Delete, "Borrar ${r.title}") }
                }
            }
            TextButton({ editing = CustomReminder(0, "", 9, 0) }, Modifier.padding(start = 8.dp)) {
                Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Nuevo recordatorio")
            }
        }
    }

    editing?.let { original ->
        var r by remember(original) { mutableStateOf(original) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (original.id == 0L) "Nuevo recordatorio" else "Editar recordatorio") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(r.title, { r = r.copy(title = it.take(60)) }, Modifier.fillMaxWidth(), label = { Text("Texto") },
                        placeholder = { Text("Píldora, vitaminas…") }, singleLine = true)
                    OutlinedButton({ time = r.hour * 60 + r.minute to { t -> r = r.copy(hour = t / 60, minute = t % 60) } }, Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Schedule, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                        Text("Hora: ${hhmm(r.hour * 60 + r.minute)}")
                    }
                    Text("Días", style = MaterialTheme.typography.labelLarge)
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
