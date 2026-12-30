package io.github.thewolf1724.mia.ui

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import android.os.Build
import android.content.Intent
import android.content.Context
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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.sp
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
import android.app.KeyguardManager
import io.github.thewolf1724.mia.update.UpdateReceiver
import io.github.thewolf1724.mia.update.Updater
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.delay

private const val ACTION_LOG = "io.github.thewolf1724.mia.OPEN_LOG"
private const val ACTION_CALENDAR = "io.github.thewolf1724.mia.OPEN_CALENDAR"

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Que otra app no pueda dibujar encima para engañar con los toques.
        if (Build.VERSION.SDK_INT >= 31) window.setHideOverlayWindows(true)
        if (savedInstanceState == null) {
            relockIfPicking()
            takeShortcut(intent)
        }
        // Protegido desde el primer fotograma (recientes y capturas); se quita al saber que no hay bloqueo.
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContent { MiaTheme { Surface(Modifier.fillMaxSize()) { Root(this) } } }
    }

    /** Volver por el icono o un atajo cierra el selector: no puede servir para entrar sin desbloquear. */
    private fun relockIfPicking() {
        if (Session.pickerSince == 0L) return
        Session.unlocked = false
        Session.pickerSince = 0L
    }

    private fun takeShortcut(intent: Intent?) {
        Session.shortcut = when (intent?.action) { ACTION_LOG -> "log"; ACTION_CALENDAR -> "calendar"; else -> null }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        relockIfPicking()
        takeShortcut(intent)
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

private enum class Tab(val label: String) { TODAY("Hoy"), CALENDAR("Calendario"), ANALYSIS("Análisis"), SETTINGS("Ajustes") }

@Composable
private fun Root(activity: FragmentActivity) {
    val repo = rememberRepo()
    val settings by repo.settings.collectAsStateWithLifecycle(null)
    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    var sub by rememberSaveable { mutableStateOf("") } // "", "reminders", "categories", "cycle", "privacy", "backup", "about"
    var logOpen by rememberSaveable { mutableStateOf(false) }
    var logDay by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    var today by remember { mutableStateOf(LocalDate.now()) }
    LaunchedEffect(today) {
        val midnight = today.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant()
        delay(Duration.between(Instant.now(), midnight).toMillis().coerceAtLeast(0) + 1_000)
        val now = LocalDate.now()
        if (logDay == today.toEpochDay()) logDay = now.toEpochDay()
        today = now
    }
    LifecycleResumeEffect(Unit) {
        val now = LocalDate.now()
        if (now != today) {
            if (logDay == today.toEpochDay()) logDay = now.toEpochDay()
            today = now
        }
        onPauseOrDispose {}
    }

    // Apertura de la base cifrada y aviso de pérdida de clave (SEC-STO-04).
    val holder = rememberSaveableStateHolder()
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
        Session.pinRequest = null
        LockScreen(activity, s.pin)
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

    LaunchedEffect(s.updateCheck) { UpdateReceiver.setEnabled(activity.applicationContext, s.updateCheck) }
    LifecycleResumeEffect(s.updateCheck) {
        if (s.updateCheck) Updater.checkIfDue(activity)
        onPauseOrDispose {}
    }

    fun openLog(date: LocalDate) { logDay = date.toEpochDay(); logOpen = true }
    BackHandler(sub.isNotEmpty() || logOpen || tab != Tab.TODAY) {
        when {
            sub.isNotEmpty() -> sub = ""
            logOpen -> logOpen = false
            else -> tab = Tab.TODAY
        }
    }

    LaunchedEffect(Session.shortcut) {
        when (Session.shortcut) {
            "log" -> { sub = ""; openLog(today) }
            "calendar" -> { sub = ""; logOpen = false; tab = Tab.CALENDAR }
        }
        Session.shortcut = null
    }
    s.pin?.let { PinRequestDialog(it) }
    holder.SaveableStateProvider("main") { Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            bottomBar = { BottomBar(tab, onTab = { tab = it; sub = "" }, onLog = { openLog(today) }) },
        ) { padding ->
            Box(Modifier.padding(padding).consumeWindowInsets(padding).statusBarsPadding()) {
                Crossfade(tab, label = "pestaña") { t ->
                    when (t) {
                        Tab.TODAY -> TodayScreen(today, onLog = { openLog(today) }, onReminders = { sub = "reminders" }, onBackup = { sub = "backup" })
                        Tab.CALENDAR -> CalendarScreen(today, ::openLog)
                        Tab.ANALYSIS -> AnalysisScreen(today)
                        Tab.SETTINGS -> SettingsScreen(onOpen = { sub = it })
                    }
                }
            }
        }
        // El registro se dibuja como hoja a pantalla completa en esta misma ventana (FLAG_SECURE, teclado).
        AnimatedVisibility(
            logOpen, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut(),
        ) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                Box(Modifier.statusBarsPadding().imePadding()) {
                    LogSheet(LocalDate.ofEpochDay(logDay), today, onDate = { logDay = it.toEpochDay() },
                        onClose = { logOpen = false }, onEdit = { sub = "categories" })
                }
            }
        }
        if (sub.isNotEmpty()) Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Box(Modifier.safeDrawingPadding()) {
                when (sub) {
                    "reminders" -> RemindersScreen { sub = "" }
                    "categories" -> CategoriesScreen { sub = "" }
                    "cycle" -> CycleSettingsScreen { sub = "" }
                    "privacy" -> PrivacyScreen(activity) { sub = "" }
                    "backup" -> BackupScreen { sub = "" }
                    "guide" -> GuideScreen { sub = "" }
                    else -> AboutScreen { sub = "" }
                }
            }
        }
    } }
}

/** Barra inferior: cuatro destinos y, en el centro, el botón grande para registrar. */
@Composable
private fun BottomBar(tab: Tab, onTab: (Tab) -> Unit, onLog: () -> Unit) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        @Composable
        fun RowScope.item(t: Tab) {
            val selected = tab == t
            NavigationBarItem(
                selected = selected,
                onClick = { onTab(t) },
                icon = {
                    Icon(
                        when (t) {
                            Tab.TODAY -> if (selected) Icons.Rounded.Home else Icons.Outlined.Home
                            Tab.CALENDAR -> if (selected) Icons.Rounded.CalendarMonth else Icons.Outlined.CalendarMonth
                            Tab.ANALYSIS -> if (selected) Icons.Rounded.Insights else Icons.Outlined.Insights
                            Tab.SETTINGS -> if (selected) Icons.Rounded.Settings else Icons.Outlined.Settings
                        }, null,
                    )
                },
                label = {
                    // La etiqueta crece con la letra del sistema, pero con tope: «Calendario» debe caber siempre.
                    val scale = LocalDensity.current.fontScale
                    val size = if (scale > 1f) (12f / scale).sp else 12.sp
                    Text(t.label, maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelMedium.copy(fontSize = size))
                },
            )
        }
        item(Tab.TODAY)
        item(Tab.CALENDAR)
        // Ancho fijo: con letra grande, las etiquetas de los lados necesitan el resto.
        Box(Modifier.width(68.dp).height(80.dp), Alignment.Center) {
            FloatingActionButton(
                onLog, Modifier.size(60.dp), shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary,
                elevation = FloatingActionButtonDefaults.elevation(2.dp, 2.dp, 2.dp, 2.dp),
            ) { Icon(Icons.Rounded.Add, "Registrar el día", Modifier.size(30.dp)) }
        }
        item(Tab.ANALYSIS)
        item(Tab.SETTINGS)
    }
}

@Composable
private fun LockScreen(activity: FragmentActivity, pin: String?) {
    if (pin != null) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(32.dp),
            Arrangement.Center, Alignment.CenterHorizontally) {
            IconBadge(Icons.Rounded.Lock, size = 88.dp)
            Spacer(Modifier.height(24.dp))
            Text("MIA está bloqueada", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(24.dp))
            PinPrompt(pin, "Desbloquear") { Session.unlocked = true }
        }
        return
    }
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
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        IconBadge(Icons.Rounded.Lock, size = 88.dp)
        Spacer(Modifier.height(24.dp))
        Text("MIA está bloqueada", style = MaterialTheme.typography.headlineMedium)
        Text("Tus datos están protegidos.", Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        error?.let { Text(it, Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center) }
        Spacer(Modifier.height(32.dp))
        if (available) BigButton("Desbloquear", icon = Icons.Rounded.Fingerprint, onClick = ::ask)
        else {
            // Solo se entra sin autenticar si de verdad el móvil ha dejado de tener bloqueo.
            val secure = activity.getSystemService(KeyguardManager::class.java).isDeviceSecure
            Text(if (secure) "Ahora mismo no se puede pedir la huella ni el PIN." else "El móvil ya no tiene huella ni PIN configurados.",
                textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            if (secure) BigButton("Reintentar", onClick = ::ask) else BigButton("Entrar") { Session.unlocked = true }
        }
    }
}

@Composable
private fun OpenErrorScreen(activity: FragmentActivity) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        IconBadge(Icons.Rounded.Lock, MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer, 88.dp)
        Spacer(Modifier.height(24.dp))
        Text("No se han podido abrir tus datos", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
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
