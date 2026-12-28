package io.github.thewolf1724.mia.ui

import android.content.Context
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.thewolf1724.mia.MiaApp
import io.github.thewolf1724.mia.core.MiaRepository
import io.github.thewolf1724.mia.engine.Mode
import io.github.thewolf1724.mia.reminders.Reminders
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

val ES: Locale = Locale("es", "ES")
private val longFmt = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", ES)
private val dayFmt = DateTimeFormatter.ofPattern("d 'de' MMMM", ES)
private val fullFmt = DateTimeFormatter.ofPattern("d MMM yyyy", ES)

fun LocalDate.long(): String = format(longFmt).replaceFirstChar { it.uppercase() }
fun LocalDate.short(): String = format(dayFmt)
fun LocalDate.full(): String = format(fullFmt)
fun hhmm(minutes: Int): String = "%02d:%02d".format(minutes / 60, minutes % 60)
fun Double.clean(): String = if (this % 1.0 == 0.0) toLong().toString() else "%.2f".format(ES, this).trimEnd('0').trimEnd(',')
fun days(n: Long): String = if (n == 1L) "1 día" else "$n días"

val Mode.label: String
    get() = when (this) {
        Mode.CYCLE -> "Seguir mi ciclo"
        Mode.TRYING -> "Buscar embarazo"
        Mode.PREGNANCY -> "Embarazo"
        Mode.POSTPARTUM -> "Posparto o lactancia"
        Mode.PERIMENOPAUSE -> "Perimenopausia"
        Mode.HORMONAL_CONTRACEPTION -> "Anticonceptivo hormonal"
    }

const val FERTILE_WARNING = "Es una estimación. MIA no es infalible ni es un anticonceptivo."

/** Estado que vive lo que el proceso: sobrevive a giros de pantalla, nunca se guarda en disco. */
object Session {
    var unlocked by mutableStateOf(false)
    /** Momento en que se abrió un selector de archivos; 0 si no hay ninguno. */
    var pickerSince = 0L
    fun openingPicker() { pickerSince = SystemClock.elapsedRealtime() }

    /** Abre un selector de archivos sin bajar el bloqueo más de lo necesario; si no hay selector, no se cae la app. */
    fun launchPicker(context: Context, launch: () -> Unit) {
        openingPicker()
        try {
            launch()
        } catch (e: Exception) { // ActivityNotFoundException en móviles sin selector de documentos
            pickerSince = 0L
            context.toast("No hay ninguna app para elegir archivos")
        }
    }
}

/** Ámbito de la app para escrituras, copias e informes: no se cancela al cambiar de pantalla o girar el móvil. */
val appScope = MainScope()
private val writeLock = Mutex()

/** Escrituras en orden y que no se cancelan al cambiar de pantalla. Los errores nunca se registran en logs. */
fun Context.write(reschedule: Boolean = true, block: suspend MiaRepository.() -> Unit) {
    val app = applicationContext as MiaApp
    appScope.launch {
        writeLock.withLock {
            try {
                app.repository.block()
                if (reschedule) Reminders.reschedule(app)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast("No se ha podido guardar. Inténtalo de nuevo.")
            }
        }
    }
}

fun Context.toast(text: String) = Toast.makeText(applicationContext, text, Toast.LENGTH_LONG).show()

@Composable
fun rememberRepo(): MiaRepository {
    val context = LocalContext.current
    return remember { (context.applicationContext as MiaApp).repository }
}

/** Página con barra superior y contenido desplazable. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Page(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(title, Modifier.semantics { heading() }) },
            navigationIcon = { if (onBack != null) IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver") } },
            actions = actions,
            windowInsets = WindowInsets(0),
        )
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
fun Section(title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (title != null) Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            content()
        }
    }
}

@Composable
fun SwitchRow(title: String, checked: Boolean, subtitle: String? = null, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = subtitle?.let { { Text(it) } },
        trailingContent = { Switch(checked, null) },
        colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
        modifier = Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
    )
}

/** Número opcional con botones; null = automático. */
@Composable
fun OptionalStepper(title: String, value: Int?, range: IntRange, start: Int, unit: String, emptyText: String = "Automático", onChange: (Int?) -> Unit) {
    Column {
        Text(title)
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton(
                onClick = { onChange(((value ?: start) - 1).coerceIn(range)) },
            ) { Icon(Icons.Filled.Remove, "Menos: $title") }
            Text(value?.let { "$it $unit" } ?: emptyText, Modifier.padding(horizontal = 12.dp))
            FilledTonalIconButton(
                onClick = { onChange(if (value == null) start else (value + 1).coerceIn(range)) },
            ) { Icon(Icons.Filled.Add, "Más: $title") }
            if (value != null) TextButton({ onChange(null) }) { Text("Quitar") }
        }
    }
}

fun LocalDate.utcMillis(): Long = atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateDialog(initial: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val today = LocalDate.now()
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.utcMillis(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= today.utcMillis()
            override fun isSelectableYear(year: Int) = year <= today.year
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton({
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                onDismiss()
            }) { Text("Aceptar") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } },
    ) { DatePicker(state) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(initial: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val state = rememberTimePickerState(initial / 60, initial % 60, true)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton({ onPick(state.hour * 60 + state.minute); onDismiss() }) { Text("Aceptar") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } },
        title = { Text("Hora") },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { TimeInput(state) } },
    )
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton({ onConfirm(); onDismiss() }) { Text(confirm) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } },
    )
}
