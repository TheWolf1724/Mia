package io.github.thewolf1724.mia.ui

import androidx.compose.material.icons.rounded.Lock
import androidx.fragment.app.FragmentActivity
import android.app.KeyguardManager
import android.Manifest
import android.app.AlarmManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.StrokeCap
import io.github.thewolf1724.mia.engine.Mode
import java.time.Instant
import java.time.ZoneOffset
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import android.app.NotificationManager
import java.time.LocalDate

/** Estado del permiso de notificaciones y forma de pedirlo (si Android ya no deja preguntar, abre sus ajustes). */
@Composable
fun rememberNotificationPermission(): Pair<Boolean, () -> Unit> {
    val context = LocalContext.current
    // Cubre el permiso de Android 13+ y el interruptor de notificaciones de versiones anteriores.
    fun check() = context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    var granted by remember { mutableStateOf(check()) }
    var denied by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        val now = check()
        if (now && !granted) context.write {} // reprograma los avisos
        granted = now
        onPauseOrDispose {}
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        denied = !it
        if (it) context.write {} else context.toast("Puedes permitirlo en los ajustes del móvil.")
    }
    return granted to {
        if (Build.VERSION.SDK_INT >= 33 && !denied) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        else runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}

/** Estado del permiso de alarmas exactas (Android 12+) y forma de concederlo. */
@Composable
fun rememberExactAlarms(): Pair<Boolean, () -> Unit> {
    val context = LocalContext.current
    fun check() = Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    var exact by remember { mutableStateOf(check()) }
    LifecycleResumeEffect(Unit) {
        val now = check()
        if (now && !exact) context.write {} // reprograma con alarmas exactas
        exact = now
        onPauseOrDispose {}
    }
    return exact to {
        if (Build.VERSION.SDK_INT >= 31) runCatching {
            context.startActivity(
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}

/** Avisos de permisos que faltan para que los recordatorios lleguen (y a su hora). */
@Composable
fun PermissionCards() {
    val (granted, ask) = rememberNotificationPermission()
    val (exact, askExact) = rememberExactAlarms()
    if (!granted) Section("Las notificaciones están desactivadas", Icons.Rounded.NotificationsOff, MaterialTheme.colorScheme.secondaryContainer) {
        Text("Sin permiso no podrás recibir avisos.", color = MaterialTheme.colorScheme.onSecondaryContainer)
        Button(ask) { Text("Permitir notificaciones") }
    }
    if (!exact) Section("Avisos puntuales", Icons.Rounded.AlarmOn, MaterialTheme.colorScheme.secondaryContainer) {
        Text("Android puede retrasar los avisos. Permite las alarmas exactas para que lleguen a su hora.",
            color = MaterialTheme.colorScheme.onSecondaryContainer)
        OutlinedButton(askExact) { Text("Permitir alarmas exactas") }
    }
}

/** Pantallas de la bienvenida. Las de permisos solo aparecen si aplican a esta versión de Android. */
private enum class Step { WELCOME, MODE, LAST, DURATION, CYCLE, NOTIFICATIONS, ALARMS, LOCK, GUIDE_TODAY, GUIDE_LOG, GUIDE_CALENDAR, GUIDE_CUSTOM }

private val GUIDE = listOf(Step.GUIDE_TODAY, Step.GUIDE_LOG, Step.GUIDE_CALENDAR, Step.GUIDE_CUSTOM)

/**
 * Bienvenida por pasos: preguntas (una por pantalla), un permiso por pantalla explicando para qué sirve y una guía
 * breve. «Omitir tutorial» está siempre visible: guarda lo ya contestado, no pide permisos y deja la app lista.
 */
@Composable
fun Onboarding() {
    val context = LocalContext.current
    val (notifications, askNotifications) = rememberNotificationPermission()
    val (exact, askExact) = rememberExactAlarms()
    // Se decide una vez: si un permiso no existe en esta versión de Android o ya está concedido, no se pregunta.
    // Se guarda con la pantalla: al girar o cambiar de tema, los permisos ya dados no acortan la lista.
    val stepNames = rememberSaveable {
        ArrayList(Step.entries.filter {
            when (it) {
                Step.NOTIFICATIONS -> Build.VERSION.SDK_INT >= 33 && !notifications
                Step.ALARMS -> Build.VERSION.SDK_INT >= 31 && !exact
                Step.LOCK -> context.getSystemService(KeyguardManager::class.java).isDeviceSecure
                else -> true
            }
        }.map { it.name })
    }
    val steps = stepNames.map { Step.valueOf(it) }
    var index by rememberSaveable { mutableIntStateOf(0) }
    var reached by rememberSaveable { mutableIntStateOf(0) }
    var mode by rememberSaveable { mutableStateOf(Mode.CYCLE) }
    var lastStart by rememberSaveable { mutableStateOf<Long?>(null) }
    var duration by rememberSaveable { mutableStateOf<Int?>(null) }
    var cycle by rememberSaveable { mutableStateOf<Int?>(null) }
    var lock by rememberSaveable { mutableStateOf(false) }
    val askLock: () -> Unit = {
        (context as? FragmentActivity)?.authenticate("Activar bloqueo") { lock = true; Session.unlocked = true }
    }
    val step = steps[index]
    BackHandler(index > 0) { index-- }
    fun go(to: Int) { index = to.coerceIn(steps.indices); reached = maxOf(reached, index) }
    fun seen(s: Step) = steps.indexOf(s) <= reached

    /** Guarda lo contestado; lo que no se llegó a ver queda «sin indicar» (MIA lo aprenderá de los registros). */
    fun finish() {
        val start = lastStart?.let(LocalDate::ofEpochDay)
        val length = duration.takeIf { seen(Step.DURATION) }
        val chosenMode = mode
        val typicalCycle = cycle.takeIf { seen(Step.CYCLE) }
        val lockChosen = lock
        context.write {
            if (start != null) {
                val today = LocalDate.now()
                (0 until (length ?: 1)).map { start.plusDays(it.toLong()) }
                    .filter { !it.isAfter(today) }.forEach { setPeriodDay(it, true) }
            }
            updateSettings { it.copy(onboardingDone = true, mode = chosenMode, typicalPeriod = length, typicalCycle = typicalCycle, lockEnabled = it.lockEnabled || lockChosen) }
        }
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = Gutter, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (index > 0) {
                LinearProgressIndicator({ index / (steps.size - 1f) }, Modifier.weight(1f).height(6.dp), strokeCap = StrokeCap.Round,
                    gapSize = 0.dp, drawStopIndicator = {})
                Text("$index de ${steps.size - 1}", Modifier.padding(start = 12.dp), style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else Spacer(Modifier.weight(1f))
            if (index < steps.size - 1) TextButton(::finish, Modifier.heightIn(min = 48.dp)) { Text("Omitir tutorial") }
            else Spacer(Modifier.height(48.dp))
        }
        AnimatedContent(step, Modifier.weight(1f), label = "paso", transitionSpec = {
            val dir = if (targetState > initialState) 1 else -1
            (slideInHorizontally { it * dir / 4 } + fadeIn()) togetherWith (slideOutHorizontally { -it * dir / 4 } + fadeOut())
        }) { current ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Gutter, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                when (current) {
                    Step.WELCOME -> {
                        Welcome()
                        val restore = rememberImportBackup()
                        TextButton(restore, Modifier.heightIn(min = 48.dp)) { Text("Ya tengo una copia de seguridad") }
                    }
                    Step.MODE -> {
                        Question("¿Para qué quieres usar MIA?", "Puedes cambiarlo cuando quieras en Ajustes.")
                        Group { ModePicker(mode) { mode = it } }
                    }
                    Step.LAST -> {
                        Question("¿Cuándo empezó tu última regla?", "Si no lo recuerdas, no pasa nada: puedes marcarla después en el calendario.")
                        LastPeriod(lastStart) { lastStart = it }
                    }
                    Step.DURATION -> {
                        Question("¿Cuántos días suele durar tu regla?", "Una aproximación vale. MIA irá aprendiendo de lo que registres.")
                        BigStepper(duration, 1..14, 4, "días") { duration = it }
                    }
                    Step.CYCLE -> {
                        Question("¿Y tu ciclo completo?", "Desde el primer día de una regla hasta el día antes de la siguiente. En adultas lo habitual es entre 24 y 38 días (FIGO).")
                        BigStepper(cycle, 15..90, 29, "días") { cycle = it }
                    }
                    Step.NOTIFICATIONS -> PermissionPage(
                        Icons.Rounded.Notifications, "¿Te avisamos?", notifications,
                        "MIA te avisa unos días antes de la fecha estimada de la regla y, si quieres, te recuerda apuntar el día.",
                        "Si no lo permites, MIA funciona igual pero no podrá avisarte. Puedes activarlo después en Ajustes → Recordatorios.",
                    )
                    Step.ALARMS -> PermissionPage(
                        Icons.Rounded.AlarmOn, "Avisos a su hora", exact,
                        "Android puede retrasar los avisos para ahorrar batería. Con «alarmas y recordatorios» llegan a la hora que elijas. " +
                            "Se abrirá un ajuste del sistema: activa MIA y vuelve.",
                        "Si no lo permites, los avisos llegarán igualmente, pero quizá con algo de retraso.",
                    )
                    Step.LOCK -> PermissionPage(
                        Icons.Rounded.Lock, "¿Protegemos MIA?", lock,
                        "Con el bloqueo, MIA pide tu huella, cara o el PIN del móvil, impide las capturas y deja los avisos discretos.",
                        "Puedes activarlo después, y añadir un PIN propio, en Ajustes → Bloqueo y privacidad.",
                    )
                    Step.GUIDE_TODAY, Step.GUIDE_LOG, Step.GUIDE_CALENDAR, Step.GUIDE_CUSTOM -> GuidePage(GUIDE.indexOf(current))
                }
            }
        }
        Surface(color = MaterialTheme.colorScheme.surface) {
            Row(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                if (index > 0) TextButton({ go(index - 1) }, Modifier.heightIn(min = 48.dp)) { Text("Atrás") }
                Spacer(Modifier.weight(1f))
                val permission = when (step) {
                    Step.NOTIFICATIONS -> if (notifications) null else askNotifications
                    Step.ALARMS -> if (exact) null else askExact
                    Step.LOCK -> if (lock) null else askLock
                    else -> null
                }
                if (step in listOf(Step.LAST, Step.DURATION, Step.CYCLE)) TextButton({
                    when (step) { Step.LAST -> lastStart = null; Step.DURATION -> duration = null; else -> cycle = null }
                    go(index + 1)
                }, Modifier.heightIn(min = 48.dp)) { Text("No lo sé") }
                if (permission != null) TextButton({ go(index + 1) }, Modifier.heightIn(min = 48.dp)) { Text("Ahora no") }
                Spacer(Modifier.width(8.dp))
                Button(
                    { if (permission != null) permission() else if (index < steps.size - 1) go(index + 1) else finish() },
                    Modifier.heightIn(min = 56.dp).widthIn(min = 140.dp),
                    enabled = step != Step.LAST || lastStart != null,
                ) {
                    Text(
                        when {
                            permission != null -> if (step == Step.LOCK) "Activar" else "Permitir"
                            index == 0 -> "Empezar"
                            index == steps.size - 1 -> "Listo"
                            else -> "Siguiente"
                        },
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
    }
}

/** Un permiso por pantalla: para qué sirve, qué pasa si no se concede y estado actual. */
@Composable
private fun PermissionPage(
    icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, granted: Boolean, why: String, without: String,
) {
    Spacer(Modifier.height(16.dp))
    IconBadge(icon, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer, 88.dp)
    Text(title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
    Text(why, style = MaterialTheme.typography.bodyLarge)
    Text(without, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (granted) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.tertiary)
        Text("Permitido", color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.titleMedium)
    }
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.tertiaryContainer) {
        Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.CloudOff, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
            Text("MIA no envía tus datos a ningún sitio: se quedan en este móvil.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onTertiaryContainer)
        }
    }
}

@Composable
private fun Welcome() {
    Spacer(Modifier.height(24.dp))
    Box(Modifier.fillMaxWidth(), Alignment.Center) {
        CycleRing(DEMO_RING, Modifier.width(200.dp)) {
            Icon(Icons.Rounded.Favorite, null, Modifier.size(44.dp), MaterialTheme.colorScheme.primary)
        }
    }
    Text("Hola, soy MIA", style = MaterialTheme.typography.displaySmall, modifier = Modifier.semantics { heading() })
    Text("Tu asistente para entender tu ciclo, a tu ritmo.", style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    listOf(
        Icons.Rounded.PhoneAndroid to "Todo se queda en tu móvil",
        Icons.Rounded.CloudOff to "Sin cuenta, sin anuncios y sin enviar datos",
        Icons.Rounded.Tune to "Registra lo que te importe y crea lo tuyo",
    ).forEach { (icon, text) ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            IconBadge(icon, MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
            Text(text, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun Question(title: String, hint: String) {
    Column(Modifier.padding(top = 16.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
        Text(hint, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LastPeriod(value: Long?, onPick: (Long?) -> Unit) {
    val today = LocalDate.now()
    val state = rememberDatePickerState(
        initialSelectedDateMillis = value?.let { LocalDate.ofEpochDay(it).utcMillis() },
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= today.utcMillis()
            override fun isSelectableYear(year: Int) = year <= today.year
        },
    )
    LaunchedEffect(state.selectedDateMillis) {
        onPick(state.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay() })
    }
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        DatePicker(state, title = null, headline = null, showModeToggle = false,
            colors = DatePickerDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow))
    }
    value?.let { Text("Elegido: ${LocalDate.ofEpochDay(it).long()}", style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary) }
}

@Composable
private fun BigStepper(value: Int?, range: IntRange, start: Int, unit: String, onChange: (Int?) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Stepper(
            value?.let { "$it $unit" } ?: "Sin indicar", "Duración", big = true,
            canMinus = value == null || value > range.first, canPlus = value == null || value < range.last,
            onMinus = { onChange(((value ?: start) - 1).coerceIn(range)) },
            onPlus = { onChange(if (value == null) start else (value + 1).coerceIn(range)) },
        )
    }
}
