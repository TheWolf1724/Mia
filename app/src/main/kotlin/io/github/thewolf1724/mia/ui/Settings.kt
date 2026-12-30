package io.github.thewolf1724.mia.ui

import androidx.compose.material3.OutlinedButton
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.rounded.Password
import io.github.thewolf1724.mia.security.AppPin
import android.app.KeyguardManager
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.Alignment
import io.github.thewolf1724.mia.BuildConfig
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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
import io.github.thewolf1724.mia.update.Updater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.time.LocalDate

private const val MAX_BACKUP = 50 * 1024 * 1024

private const val SQLCIPHER_LICENSE = "SQLCipher. Copyright (c) 2025, ZETETIC LLC. All rights reserved.\n\n" +
    "Redistribution and use in source and binary forms, with or without modification, are permitted provided that the " +
    "following conditions are met: * Redistributions of source code must retain the above copyright notice, this list of " +
    "conditions and the following disclaimer. * Redistributions in binary form must reproduce the above copyright notice, " +
    "this list of conditions and the following disclaimer in the documentation and/or other materials provided with the " +
    "distribution. * Neither the name of the ZETETIC LLC nor the names of its contributors may be used to endorse or " +
    "promote products derived from this software without specific prior written permission.\n\n" +
    "THIS SOFTWARE IS PROVIDED BY ZETETIC LLC ''AS IS'' AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED " +
    "TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL " +
    "ZETETIC LLC BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, " +
    "BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS " +
    "INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT " +
    "(INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE " +
    "POSSIBILITY OF SUCH DAMAGE."

@Composable
fun SettingsScreen(onOpen: (String) -> Unit) {
    val reauth = rememberReauth()
    val context = LocalContext.current
    val repo = rememberRepo()
    val settings by repo.settings.collectAsStateWithLifecycle(null)
    var wiping by rememberSaveable { mutableStateOf(false) }
    val c = LocalCycleColors.current

    Page("Ajustes") {
        val s = settings ?: return@Page
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Icon(Icons.Rounded.Shield, null)
                Text("Tus datos solo están en este móvil. MIA no los envía a ningún sitio.", style = MaterialTheme.typography.bodyMedium)
            }
        }
        Group("Tu ciclo") {
            NavRow("Mi ciclo y modo", Icons.Rounded.Autorenew, s.mode.label, c.periodSoft, c.onPeriodSoft) { onOpen("cycle") }
            RowDivider()
            NavRow("Recordatorios", Icons.Rounded.NotificationsNone,
                listOfNotNull("Regla".takeIf { s.periodReminders }, "diario".takeIf { s.dailyReminder }, "fértil".takeIf { s.fertileReminder })
                    .joinToString(", ").replaceFirstChar { it.uppercase() }.ifEmpty { "Desactivados" }) { onOpen("reminders") }
            RowDivider()
            NavRow("Categorías y opciones", Icons.Rounded.Tune, "Muestra, oculta o crea las tuyas",
                MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer) { onOpen("categories") }
        }
        Group("Privacidad y datos") {
            NavRow("Bloqueo y privacidad", Icons.Rounded.Lock, if (s.lockEnabled) "Bloqueo activado" else "Sin bloqueo",
                MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer) { onOpen("privacy") }
            RowDivider()
            NavRow("Copia de seguridad", Icons.Rounded.Backup, s.lastBackup?.let { "Última copia: ${it.short()}" } ?: "Aún no has hecho ninguna",
                MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer) { onOpen("backup") }
        }
        UpdateCard()
        Group("Actualizaciones") {
            SwitchRow("Buscar actualizaciones", s.updateCheck, "Cada día a las 15:00",
                Icons.Rounded.SystemUpdate) { on -> context.write { updateSettings { it.copy(updateCheck = on) } } }
            RowDivider()
            NavRow("Buscar ahora", Icons.Rounded.Refresh, Updater.message ?: "Versión ${BuildConfig.VERSION_NAME}",
                c.luteal, c.onLuteal, showChevron = false) { Updater.check(context, manual = true) }
        }
        Group("MIA") {
            NavRow("Guía de uso", Icons.Rounded.School, "Cómo funciona MIA en cuatro pantallas", c.luteal, c.onLuteal) { onOpen("guide") }
            RowDivider()
            NavRow("Acerca de MIA", Icons.Rounded.Info, "Versión, avisos y licencias", c.luteal, c.onLuteal) { onOpen("about") }
            RowDivider()
            NavRow("Borrar todos los datos", Icons.Rounded.DeleteForever, null, MaterialTheme.colorScheme.errorContainer,
                MaterialTheme.colorScheme.onErrorContainer, titleColor = MaterialTheme.colorScheme.error, showChevron = false) { wiping = true }
        }
        Disclaimer("MIA es una ayuda, no un producto sanitario: no diagnostica ni sirve como anticonceptivo.")
    }
    if (wiping) ConfirmDialog(
        "¿Borrar todo?", "Se eliminarán todos tus registros, ajustes y recordatorios. No se puede deshacer.",
        "Borrar todo", { wiping = false },
    ) { reauth("Borrar todos los datos") { context.write { wipeAll() } } }
}

@Composable
fun CycleSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val repo = rememberRepo()
    val settings by repo.settings.collectAsStateWithLifecycle(null)
    fun update(change: (Settings) -> Settings) = context.write { updateSettings(change) }
    Page("Mi ciclo y modo", onBack) {
        val s = settings ?: return@Page
        Group("¿Para qué usas MIA?") { ModePicker(s.mode) { m -> update { it.copy(mode = m) } } }
        Group("Duraciones") {
            Text("Si no las indicas, MIA aprende de tus registros.", Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OptionalStepper("Duración habitual del ciclo", s.typicalCycle, 15..90, 29, "días") { v -> update { it.copy(typicalCycle = v) } }
            RowDivider()
            OptionalStepper("Duración habitual de la regla", s.typicalPeriod, 1..14, 4, "días") { v -> update { it.copy(typicalPeriod = v) } }
            RowDivider()
            OptionalStepper("Fase lútea", s.lutealLength, 8..18, 13, "días", subtitle = "Días entre la ovulación y la regla siguiente") { v ->
                update { it.copy(lutealLength = v) }
            }
            RowDivider()
            Box(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) { BirthYear(s.birthYear) { v -> update { it.copy(birthYear = v) } } }
        }
        Group("Ventana fértil") {
            SwitchRow("Mostrar ventana fértil", s.showFertile, "En Hoy, Calendario y avisos", Icons.Rounded.Spa) { on -> update { it.copy(showFertile = on) } }
        }
        Disclaimer(FERTILE_WARNING)
    }
}

/** Selector de modo en filas con icono y explicación breve. */
@Composable
fun ModePicker(current: Mode, onPick: (Mode) -> Unit) {
    Mode.entries.forEachIndexed { i, mode ->
        if (i > 0) RowDivider()
        val selected = current == mode
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp).selectable(selected, role = Role.RadioButton) { onPick(mode) }
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            IconBadge(mode.icon,
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
            Column(Modifier.weight(1f)) {
                Text(mode.label, style = MaterialTheme.typography.titleMedium)
                Text(mode.hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            RadioButton(selected, null)
        }
    }
}

@Composable
fun PrivacyScreen(activity: FragmentActivity, onBack: () -> Unit) {
    val context = LocalContext.current
    val repo = rememberRepo()
    val settings by repo.settings.collectAsStateWithLifecycle(null)
    fun update(change: (Settings) -> Settings) = context.write { updateSettings(change) }
    val reauth = rememberReauth()
    var newPin by remember { mutableStateOf(false) }
    if (newPin) NewPinDialog({ newPin = false }) { chars ->
        newPin = false
        appScope.launch {
            val stored = withContext(Dispatchers.Default) { AppPin.create(chars) }
            chars.fill('0')
            Session.unlocked = true
            context.write { updateSettings { it.copy(pin = stored) } }
        }
    }
    Page("Bloqueo y privacidad", onBack) {
        val s = settings ?: return@Page
        Group {
            SwitchRow("Bloquear con huella o PIN", s.lockEnabled, "También impide las capturas de pantalla", Icons.Rounded.Fingerprint) { on ->
                val pin = s.pin
                if (pin != null) Session.pinRequest = "Quitar bloqueo" to { update { it.copy(lockEnabled = false, pin = null) } }
                else if (!activity.getSystemService(KeyguardManager::class.java).isDeviceSecure) {
                    // Sin bloqueo en el móvil no se puede activar, pero sí desactivar.
                    if (on) context.toast("Configura antes una huella o un PIN en el móvil.") else update { it.copy(lockEnabled = false) }
                } else activity.authenticate(if (on) "Activar bloqueo" else "Quitar bloqueo") {
                    Session.unlocked = true
                    update { it.copy(lockEnabled = on) }
                }
            }
            if (s.lockEnabled) {
                RowDivider()
                SwitchRow("PIN propio de MIA", s.pin != null, "Saber el PIN del móvil no bastará", Icons.Rounded.Password) { on ->
                    val pin = s.pin
                    if (on) reauth("Crear PIN de MIA") { newPin = true }
                    else if (pin != null) Session.pinRequest = "Quitar el PIN de MIA" to { update { it.copy(pin = null) } }
                }
            }
            RowDivider()
            SwitchRow("Notificaciones discretas", s.discreetNotifications || s.lockEnabled,
                if (s.lockEnabled) "Siempre activas con el bloqueo" else "No muestran datos íntimos", Icons.Rounded.VisibilityOff) { on ->
                update { it.copy(discreetNotifications = on) }
            }
        }
        Section(container = MaterialTheme.colorScheme.tertiaryContainer) {
            listOf(
                Icons.Rounded.CloudOff to "Sin cuenta ni anuncios. Internet solo para buscar versiones nuevas en GitHub.",
                Icons.Rounded.EnhancedEncryption to "Tus registros se guardan cifrados en este móvil.",
                Icons.Rounded.Backup to "Las copias de seguridad van cifradas con tu frase de paso.",
            ).forEach { (icon, text) ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(icon, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onTertiaryContainer)
                }
            }
        }
    }
}

@Composable
fun BackupScreen(onBack: () -> Unit) {
    Page("Copia de seguridad", onBack) { Backup() }
}

@Composable
fun AboutScreen(onBack: () -> Unit) {
    Page("Acerca de MIA", onBack) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CycleRing(DEMO_RING, Modifier.width(120.dp))
            Text("MIA", style = MaterialTheme.typography.headlineMedium)
            Text("Tu asistente menstrual · versión ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Section("Importante", Icons.Rounded.Info) {
            Text("MIA es una ayuda, no un producto sanitario: no diagnostica ni sirve como anticonceptivo.")
            Text("Las fechas de regla, ventana fértil y ovulación son estimaciones. MIA no es infalible: no existen «días seguros».")
            Text("Si algo te preocupa, consulta a un profesional sanitario.")
        }
        Section("Base científica", Icons.Rounded.School) {
            listOf(
                "Ciclo, regla y fase lútea de referencia: Bull y otros, npj Digital Medicine 2019 (612 613 ciclos).",
                "Variabilidad entre ciclos: Li y otros, npj Digital Medicine 2020.",
                "Ventana fértil de seis días: Wilcox y otros, NEJM 1995.",
                "Rangos habituales: FIGO (Munro y otros, 2018; revisión de 2023).",
                "Margen personal: inspirado en la inferencia conforme adaptativa (Gibbs y Candès, 2021).",
            ).forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
            Text("Los demás umbrales son decisiones de diseño de MIA, no cifras clínicas.", style = MaterialTheme.typography.bodyMedium)
        }
        Section("Licencias", Icons.Rounded.Description) {
            Text("Tipografía Nunito © The Nunito Project Authors, con licencia SIL Open Font License 1.1.", style = MaterialTheme.typography.bodyMedium)
            Text("Iconos Material Symbols © Google, con licencia Apache 2.0.", style = MaterialTheme.typography.bodyMedium)
            Text("AndroidX, Jetpack Compose y Kotlin, con licencia Apache 2.0 (apache.org/licenses/LICENSE-2.0).",
                style = MaterialTheme.typography.bodyMedium)
            Text(SQLCIPHER_LICENSE, style = MaterialTheme.typography.bodySmall)
        }
    }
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
        label = { Text("Año de nacimiento (opcional)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        supportingText = { Text("Ayuda a ajustar la estimación según la edad") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}

/** Primero se elige el archivo y después la frase, para no tener que conservarla en memoria. */
@Composable
private fun Backup() {
    val context = LocalContext.current
    val reauth = rememberReauth()
    var exportTo by rememberSaveable { mutableStateOf<String?>(null) }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) {
        Session.pickerSince = 0L
        exportTo = it?.toString()
    }
    val startImport = rememberImportBackup()
    val repo = rememberRepo()
    var canUndo by remember { mutableStateOf(false) }
    var undoing by remember { mutableStateOf(false) }
    LaunchedEffect(BackupState.busy, undoing) { canUndo = repo.canUndoImport() }
    if (undoing) ConfirmDialog("¿Deshacer la importación?", "Volverás a los datos que había antes de importar. Lo que hayas apuntado después se perderá.", "Deshacer", { undoing = false }) {
        reauth("Deshacer la importación") {
            context.write { undoImport(); canUndo = false; context.toast("Datos anteriores recuperados") }
        }
    }
    if (canUndo) Section("Última importación", Icons.Rounded.EventRepeat) {
        OutlinedButton({ undoing = true }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Deshacer la importación") }
    }

    Section("Copia cifrada", Icons.Rounded.EnhancedEncryption) {
        Text("Guárdala donde quieras (otra carpeta, un pendrive, tu nube). Sin la frase de paso no se puede recuperar.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        BigButton("Exportar copia", icon = Icons.Rounded.Upload, enabled = !BackupState.busy) {
            reauth("Exportar tus datos") { Session.launchPicker(context) { create.launch("mia-${LocalDate.now()}.mia") } }
        }
        OutlinedButton(startImport, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = !BackupState.busy) {
            Icon(Icons.Rounded.Download, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Importar copia")
        }
        if (BackupState.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    }
    Disclaimer("Importar una copia sustituye todos los datos actuales.")

    exportTo?.let { target ->
        val uri = Uri.parse(target)
        PassphraseDialog(
            "Frase para la copia", PASSPHRASE_RULE + " Apúntala: no se puede recuperar.", repeat = true,
            onDismiss = {
                exportTo = null
                context.contentResolver.deleteIfEmpty(uri)
            },
        ) { pass ->
            exportTo = null
            val app = context.applicationContext as MiaApp
            BackupState.busy = true
            appScope.launch {
                val wasEmpty = app.contentResolver.isEmptyDocument(uri)
                val ok = try {
                    val data = app.repository.exportBackup(pass)
                    withContext(Dispatchers.IO) { app.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(data) } }
                    app.repository.updateSettings { it.copy(lastBackup = LocalDate.now()) }
                    true
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    false
                } finally {
                    pass.fill('\u0000')
                    BackupState.busy = false
                }
                // Un archivo nuevo a medio escribir se retira; uno que ya existía no se borra nunca.
                if (!ok && wasEmpty) runCatching { DocumentsContract.deleteDocument(app.contentResolver, uri) }
                app.toast(if (ok) "Copia guardada" else "No se ha podido crear la copia")
            }
        }
    }
}

private const val PASSPHRASE_RULE =
    "Al menos 12 caracteres o 5 palabras, variados y que no sean solo números."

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
    val reauth = rememberReauth()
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
                } catch (e: OutOfMemoryError) {
                    "La copia es demasiado grande para este móvil"
                } finally {
                    pass.fill('\u0000')
                    BackupState.busy = false
                }
                app.toast(message)
            }
        }
    }
    return { if (!BackupState.busy) reauth("Importar una copia") { Session.launchPicker(context) { open.launch(arrayOf("*/*")) } } }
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
