package io.github.thewolf1724.mia.ui

import android.os.Bundle
import android.os.Process
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.thewolf1724.mia.security.KeyLoss
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Protegido desde el primer fotograma (recientes y capturas); se quita al saber que no hay bloqueo.
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContent { MiaTheme { Surface(Modifier.fillMaxSize()) { Root(this) } } }
    }

    override fun onStart() {
        super.onStart()
        // Si el selector de archivos se deja abierto mucho rato, se vuelve a bloquear.
        if (Session.pickerSince != 0L && SystemClock.elapsedRealtime() - Session.pickerSince > 120_000) {
            Session.unlocked = false
            Session.pickerSince = 0L
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations && Session.pickerSince == 0L) Session.unlocked = false
    }
}

/** Pide huella, cara o el PIN/patrón del móvil. */
fun FragmentActivity.authenticate(title: String, onError: (String) -> Unit = {}, onSuccess: () -> Unit) {
    val allowed = BIOMETRIC_WEAK or DEVICE_CREDENTIAL
    BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = onError(errString.toString())
    }).authenticate(BiometricPrompt.PromptInfo.Builder().setTitle(title).setAllowedAuthenticators(allowed).build())
}

fun FragmentActivity.canLock(): Boolean =
    BiometricManager.from(this).canAuthenticate(BIOMETRIC_WEAK or DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS

private enum class Tab(val label: String) { TODAY("Hoy"), LOG("Registro"), CALENDAR("Calendario"), ANALYSIS("Análisis"), SETTINGS("Ajustes") }

@Composable
private fun Root(activity: FragmentActivity) {
    val repo = rememberRepo()
    val settings by repo.settings.collectAsStateWithLifecycle(null)
    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    var sub by rememberSaveable { mutableStateOf("") } // "", "reminders", "categories"
    var logDay by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    var today by remember { mutableStateOf(LocalDate.now()) }
    LifecycleResumeEffect(Unit) {
        val now = LocalDate.now()
        if (now != today) {
            if (logDay == today.toEpochDay()) logDay = now.toEpochDay()
            today = now
        }
        onPauseOrDispose {}
    }

    // Apertura de la base cifrada y aviso de pérdida de clave (SEC-STO-04).
    var openError by remember { mutableStateOf(false) }
    var keyLost by remember { mutableStateOf(false) }
    var keyLossLater by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        try {
            repo.awaitOpen()
            keyLost = withContext(Dispatchers.IO) { KeyLoss.happened(activity) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            openError = true
        }
    }
    if (openError) {
        OpenErrorScreen(activity)
        return
    }

    val s = settings ?: return // nada visible hasta saber si hay bloqueo
    LaunchedEffect(s.lockEnabled) {
        if (s.lockEnabled) activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
    if (s.lockEnabled && !Session.unlocked) {
        LockScreen(activity)
        return
    }
    if (keyLost && !keyLossLater) {
        KeyLossDialog(
            onRestored = { keyLost = false },
            onDiscard = {
                keyLost = false
                appScope.launch { withContext(Dispatchers.IO) { KeyLoss.dismiss(activity.applicationContext) } }
            },
            onLater = { keyLossLater = true },
        )
    }
    if (!s.onboardingDone) {
        Onboarding()
        return
    }

    fun openLog(date: LocalDate) { logDay = date.toEpochDay(); tab = Tab.LOG; sub = "" }
    BackHandler(sub.isNotEmpty() || tab != Tab.TODAY) { if (sub.isNotEmpty()) sub = "" else tab = Tab.TODAY }

    Scaffold(
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { tab = t; sub = ""; if (t == Tab.LOG) logDay = today.toEpochDay() },
                        icon = {
                            Icon(
                                when (t) {
                                    Tab.TODAY -> Icons.Filled.Home
                                    Tab.LOG -> Icons.Filled.EditNote
                                    Tab.CALENDAR -> Icons.Filled.CalendarMonth
                                    Tab.ANALYSIS -> Icons.Filled.Insights
                                    Tab.SETTINGS -> Icons.Filled.Settings
                                }, null,
                            )
                        },
                        label = { Text(t.label, maxLines = 1, style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).consumeWindowInsets(padding).imePadding()) {
            when {
                sub == "reminders" -> RemindersScreen { sub = "" }
                sub == "categories" -> CategoriesScreen { sub = "" }
                else -> when (tab) {
                    Tab.TODAY -> TodayScreen(today, onLog = { openLog(today) }, onReminders = { sub = "reminders" })
                    Tab.LOG -> LogScreen(LocalDate.ofEpochDay(logDay), today, onDate = { logDay = it.toEpochDay() }) { sub = "categories" }
                    Tab.CALENDAR -> CalendarScreen(today, ::openLog)
                    Tab.ANALYSIS -> AnalysisScreen(today)
                    Tab.SETTINGS -> SettingsScreen(activity, onReminders = { sub = "reminders" }, onCategories = { sub = "categories" })
                }
            }
        }
    }
}

@Composable
private fun LockScreen(activity: FragmentActivity) {
    var error by remember { mutableStateOf<String?>(null) }
    // Si ya no hay bloqueo en el móvil (solo puede quitarlo quien sabe el PIN) no se puede pedir.
    var available by remember { mutableStateOf(true) }
    var prompting by remember { mutableStateOf(false) }
    fun ask() {
        available = activity.canLock()
        if (available) {
            prompting = true
            activity.authenticate("Desbloquear MIA", { prompting = false; error = it }) { prompting = false; Session.unlocked = true }
        }
    }
    // Se pide solo una vez por cada vuelta a primer plano: si se cancela, no se repite en bucle
    // (en Android < 11 el PIN se pide en otra pantalla, que detiene y reanuda esta).
    var asked by remember { mutableStateOf(false) }
    LifecycleStartEffect(Unit) {
        if (!prompting) asked = false
        onStopOrDispose {}
    }
    LifecycleResumeEffect(asked) {
        if (!asked) { asked = true; ask() }
        onPauseOrDispose {}
    }
    Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Icon(Icons.Filled.Lock, null, Modifier.size(56.dp), MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text("MIA está bloqueada", style = MaterialTheme.typography.headlineSmall)
        error?.let { Text(it, Modifier.padding(top = 8.dp)) }
        Spacer(Modifier.height(24.dp))
        if (available) Button(::ask) { Text("Desbloquear") }
        else {
            Text("El móvil ya no tiene huella ni PIN configurados.")
            Button({ Session.unlocked = true }) { Text("Entrar") }
        }
    }
}

@Composable
private fun OpenErrorScreen(activity: FragmentActivity) {
    Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Icon(Icons.Filled.Lock, null, Modifier.size(56.dp), MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(16.dp))
        Text("No se han podido abrir tus datos", style = MaterialTheme.typography.headlineSmall)
        Text(
            "El almacén de claves del móvil no responde. No se ha borrado nada. Cierra MIA y vuelve a abrirla; " +
                "si sigue pasando, reinicia el móvil.",
            Modifier.padding(top = 8.dp),
        )
        Spacer(Modifier.height(24.dp))
        Button({ activity.finishAndRemoveTask(); Process.killProcess(Process.myPid()) }) { Text("Cerrar MIA") }
    }
}

/** La clave de la base se perdió (cambio de seguridad del móvil, restauración…): los datos viejos se apartaron. */
@Composable
private fun KeyLossDialog(onRestored: () -> Unit, onDiscard: () -> Unit, onLater: () -> Unit) {
    val restore = rememberImportBackup(onRestored)
    var confirmDiscard by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = {},
        title = { Text("No se pueden leer tus datos anteriores") },
        text = {
            Text(
                "Android ha invalidado la clave que protegía tus datos (por ejemplo, tras cambiar el bloqueo del móvil). " +
                    "No se ha borrado nada, pero sin esa clave no se pueden descifrar. Si tienes una copia de seguridad " +
                    "de MIA, restáurala ahora. Mientras tanto, MIA empieza con datos nuevos.",
            )
        },
        confirmButton = { TextButton(restore, enabled = !BackupState.busy) { Text("Restaurar copia") } },
        dismissButton = {
            Row {
                TextButton(onLater) { Text("Más tarde") }
                TextButton({ confirmDiscard = true }) { Text("Descartar") }
            }
        },
    )
    if (confirmDiscard) ConfirmDialog(
        "¿Descartar los datos ilegibles?", "Se eliminarán los archivos que ya no se pueden descifrar. No se puede deshacer.",
        "Descartar", { confirmDiscard = false }, onDiscard,
    )
}
