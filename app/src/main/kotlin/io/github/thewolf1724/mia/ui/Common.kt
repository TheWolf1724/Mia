package io.github.thewolf1724.mia.ui

import androidx.lifecycle.Lifecycle
import android.os.Build
import android.app.KeyguardManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.fragment.app.FragmentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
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
private val tinyFmt = DateTimeFormatter.ofPattern("d MMM", ES)
/** «12 ene» (sin punto final). */
fun LocalDate.tiny(): String = format(tinyFmt).trimEnd('.')
private val weekdayFmt = DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM", ES)
fun LocalDate.weekday(): String = format(weekdayFmt).replaceFirstChar { it.uppercase() }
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
    /** Acción pendiente del PIN propio: título y qué hacer si acierta. */
    var pinRequest by mutableStateOf<Pair<String, () -> Unit>?>(null)
    /** Atajo del icono pendiente de atender ("log" o "calendar"). */
    var shortcut by mutableStateOf<String?>(null)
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

/**
 * Con el bloqueo activado, las acciones que sacan o destruyen datos vuelven a pedir la identidad: así no basta
 * con encontrar MIA ya abierta.
 */
@Composable
fun rememberReauth(): (String, () -> Unit) -> Unit {
    val context = LocalContext.current
    val settings by rememberRepo().settings.collectAsStateWithLifecycle(null)
    return { title, action ->
        val activity = context as? FragmentActivity
        // Solo se omite si el móvil no tiene ningún bloqueo; un fallo pasajero del lector no abre nada.
        val pin = settings?.pin
        if (settings?.lockEnabled == false) action()
        else if (pin != null) Session.pinRequest = title to action
        else if (!context.getSystemService(KeyguardManager::class.java).isDeviceSecure) action()
        else if (activity != null) {
            // Antes de Android 10 el PIN es otra pantalla y MIA no debe bloquearse por ella.
            if (Build.VERSION.SDK_INT < 29) Session.openingPicker()
            activity.authenticate(title, onError = {
                Session.pickerSince = 0L
                // Si se abandonó la app con el diálogo abierto, queda bloqueada.
                if (!activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) Session.unlocked = false
            }) {
                Session.pickerSince = 0L
                action()
            }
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

/** Solo un archivo recién creado está vacío; si el tamaño no se sabe, se da por hecho que tiene algo. */
fun ContentResolver.isEmptyDocument(uri: Uri): Boolean = runCatching {
    query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { it.moveToFirst() && !it.isNull(0) && it.getLong(0) == 0L }
}.getOrNull() == true

/** Retira el archivo que se acaba de crear en el selector, sin tocar nunca uno que ya existiera. */
fun ContentResolver.deleteIfEmpty(uri: Uri) {
    if (isEmptyDocument(uri)) runCatching { DocumentsContract.deleteDocument(this, uri) }
}
