package io.github.thewolf1724.mia.ui

import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.thewolf1724.mia.MiaApp
import io.github.thewolf1724.mia.core.Settings
import io.github.thewolf1724.mia.engine.Mode
import io.github.thewolf1724.mia.reminders.Reminders
import io.github.thewolf1724.mia.security.BackupCrypto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.time.LocalDate

private const val MAX_BACKUP = 50 * 1024 * 1024

@Composable
fun SettingsScreen(activity: FragmentActivity, onReminders: () -> Unit, onCategories: () -> Unit) {
    val context = LocalContext.current
    val repo = rememberRepo()
    val settings by repo.settings.collectAsStateWithLifecycle(null)
    var wiping by rememberSaveable { mutableStateOf(false) }
    fun update(change: (Settings) -> Settings) = context.write { updateSettings(change) }

    Page("Ajustes") {
        val s = settings ?: return@Page
        Section {
            Button(onReminders, Modifier.fillMaxWidth()) { Text("🔔 Recordatorios") }
            Button(onCategories, Modifier.fillMaxWidth()) { Text("🧩 Categorías y opciones") }
        }
        Section("Modo") {
            Mode.entries.forEach { mode ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .selectable(s.mode == mode, role = Role.RadioButton) { update { it.copy(mode = mode) } },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(s.mode == mode, null)
                    Text(mode.label, Modifier.padding(start = 12.dp))
                }
            }
        }
        Section("Mi ciclo") {
            Text("Si no los indicas, MIA aprende de tus registros.", style = MaterialTheme.typography.bodySmall)
            OptionalStepper("Duración habitual del ciclo", s.typicalCycle, 15..90, 28, "días") { v -> update { it.copy(typicalCycle = v) } }
            OptionalStepper("Duración habitual de la regla", s.typicalPeriod, 1..14, 5, "días") { v -> update { it.copy(typicalPeriod = v) } }
            OptionalStepper("Fase lútea", s.lutealLength, 8..18, 13, "días") { v -> update { it.copy(lutealLength = v) } }
            BirthYear(s.birthYear) { v -> update { it.copy(birthYear = v) } }
            SwitchRow("Mostrar ventana fértil", s.showFertile, FERTILE_WARNING) { on -> update { it.copy(showFertile = on) } }
        }
        Section("Privacidad") {
            SwitchRow("Bloquear con huella o PIN", s.lockEnabled, "También impide las capturas de pantalla") { on ->
                if (!activity.canLock()) {
                    // Sin bloqueo en el móvil no se puede activar, pero sí desactivar.
                    if (on) context.toast("Configura antes una huella o un PIN en el móvil.") else update { it.copy(lockEnabled = false) }
                } else activity.authenticate(if (on) "Activar bloqueo" else "Quitar bloqueo") {
                    Session.unlocked = true
                    update { it.copy(lockEnabled = on) }
                }
            }
            SwitchRow("Notificaciones discretas", s.discreetNotifications || s.lockEnabled, if (s.lockEnabled) "Siempre activas con el bloqueo" else null) { on -> update { it.copy(discreetNotifications = on) } }
            Text("Tus datos solo están en este móvil. MIA no tiene permiso de internet.", style = MaterialTheme.typography.bodySmall)
        }
        Backup()
        Section("Zona delicada") {
            OutlinedButton({ wiping = true }, colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                Text("Borrar todos los datos")
            }
        }
        Text("MIA es una ayuda, no un producto sanitario: no diagnostica ni sirve como anticonceptivo.", style = MaterialTheme.typography.bodySmall)
    }
    if (wiping) ConfirmDialog(
        "¿Borrar todo?", "Se eliminarán todos tus registros, ajustes y recordatorios. No se puede deshacer.",
        "Borrar todo", { wiping = false },
    ) { context.write { wipeAll() } }
}

@Composable
private fun BirthYear(value: Int?, onChange: (Int?) -> Unit) {
    var text by rememberSaveable { mutableStateOf(value?.toString().orEmpty()) }
    OutlinedTextField(
        text,
        {
            text = it.filter(Char::isDigit).take(4)
            val year = text.toIntOrNull()
            if (text.isEmpty()) onChange(null) else if (year != null && year in 1920..LocalDate.now().year) onChange(year)
        },
        label = { Text("Año de nacimiento (opcional)") }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}

/** Primero se elige el archivo y después la frase, para no tener que conservarla en memoria. */
@Composable
private fun Backup() {
    val context = LocalContext.current
    var exportTo by rememberSaveable { mutableStateOf<String?>(null) }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) {
        Session.pickerSince = 0L
        exportTo = it?.toString()
    }
    val startImport = rememberImportBackup()

    Section("Copia de seguridad cifrada") {
        Text("Guárdala donde quieras. Sin la frase de paso no se puede recuperar.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ Session.launchPicker(context) { create.launch("mia-${LocalDate.now()}.mia") } }, enabled = !BackupState.busy) { Text("Exportar") }
            OutlinedButton(startImport, enabled = !BackupState.busy) { Text("Importar") }
        }
        if (BackupState.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    }

    exportTo?.let { target ->
        val uri = Uri.parse(target)
        PassphraseDialog(
            "Frase para la copia", PASSPHRASE_RULE + " Apúntala: no se puede recuperar.", repeat = true,
            onDismiss = {
                exportTo = null
                runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
            },
        ) { pass ->
            exportTo = null
            val app = context.applicationContext as MiaApp
            BackupState.busy = true
            appScope.launch {
                val ok = try {
                    val data = app.repository.exportBackup(pass)
                    withContext(Dispatchers.IO) { app.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(data) } }
                    true
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    false
                } finally {
                    pass.fill('\u0000')
                    BackupState.busy = false
                }
                if (!ok) runCatching { DocumentsContract.deleteDocument(app.contentResolver, uri) }
                app.toast(if (ok) "Copia guardada" else "No se ha podido crear la copia")
            }
        }
    }
}

private const val PASSPHRASE_RULE =
    "Mínimo ${BackupCrypto.MIN_PASSPHRASE_CHARS} caracteres o ${BackupCrypto.MIN_PASSPHRASE_WORDS} palabras."

/** Estado de copia en curso; vive en el proceso para sobrevivir a giros y cambios de pestaña. */
object BackupState {
    var busy by mutableStateOf(false)
}

/**
 * Flujo de restauración reutilizable (Ajustes y aviso de pérdida de clave): elegir archivo → frase → importar.
 * Devuelve la acción que lo inicia; [onRestored] se llama en el hilo principal si la copia se ha restaurado.
 */
@Composable
fun rememberImportBackup(onRestored: () -> Unit = {}): () -> Unit {
    val context = LocalContext.current
    var importFrom by rememberSaveable { mutableStateOf<String?>(null) }
    val restored by rememberUpdatedState(onRestored)
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        Session.pickerSince = 0L
        importFrom = it?.toString()
    }
    importFrom?.let { source ->
        PassphraseDialog(
            "Importar copia", "Sustituirá TODOS los datos actuales por los de la copia.", repeat = false,
            onDismiss = { importFrom = null },
        ) { pass ->
            importFrom = null
            val app = context.applicationContext as MiaApp
            BackupState.busy = true
            appScope.launch {
                val message = try {
                    val data = withContext(Dispatchers.IO) { readLimited(app, Uri.parse(source)) }
                    app.repository.importBackup(data, pass)
                    Reminders.reschedule(app)
                    restored()
                    "Datos recuperados"
                } catch (e: CancellationException) {
                    throw e
                } catch (e: IllegalArgumentException) {
                    "La frase o el archivo no son válidos"
                } catch (e: Exception) {
                    "No se ha podido leer la copia"
                } finally {
                    pass.fill('\u0000')
                    BackupState.busy = false
                }
                app.toast(message)
            }
        }
    }
    return { if (!BackupState.busy) Session.launchPicker(context) { open.launch(arrayOf("*/*")) } }
}

private fun readLimited(app: MiaApp, uri: Uri): ByteArray = app.contentResolver.openInputStream(uri)!!.use { input ->
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(16 * 1024)
    while (true) {
        val n = input.read(buffer)
        if (n < 0) break
        out.write(buffer, 0, n)
        require(out.size() <= MAX_BACKUP)
    }
    out.toByteArray()
}

@Composable
private fun PassphraseDialog(title: String, text: String, repeat: Boolean, onDismiss: () -> Unit, onConfirm: (CharArray) -> Unit) {
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    // Misma regla que data/ (BackupCrypto): 12 caracteres o 5 palabras.
    val valid = if (repeat) BackupCrypto.isAcceptablePassphrase(first.toCharArray()) && first == second else first.isNotEmpty()
    AlertDialog(
        onDismissRequest = {},
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text)
                Secret("Frase de paso", first) { first = it }
                if (repeat) Secret("Repítela", second) { second = it }
                if (repeat && first.isNotEmpty() && !BackupCrypto.isAcceptablePassphrase(first.toCharArray()))
                    Text(PASSPHRASE_RULE, color = MaterialTheme.colorScheme.error)
                if (repeat && second.isNotEmpty() && first != second) Text("No coinciden", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = { TextButton({ onConfirm(first.toCharArray()) }, enabled = valid) { Text("Continuar") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } },
    )
}

@Composable
private fun Secret(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, onChange, label = { Text(label) }, singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
    )
}
