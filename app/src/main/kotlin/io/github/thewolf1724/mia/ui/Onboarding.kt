package io.github.thewolf1724.mia.ui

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
import java.time.LocalDate

/** Estado del permiso de notificaciones y forma de pedirlo (si Android ya no deja preguntar, abre sus ajustes). */
@Composable
fun rememberNotificationPermission(): Pair<Boolean, () -> Unit> {
    val context = LocalContext.current
    fun check() = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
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

private const val STEPS = 6

/** Bienvenida por pasos: una pregunta por pantalla, progreso arriba y botones siempre visibles abajo. */
@Composable
fun Onboarding() {
    val context = LocalContext.current
    var step by rememberSaveable { mutableIntStateOf(0) }
    var mode by rememberSaveable { mutableStateOf(Mode.CYCLE) }
    var lastStart by rememberSaveable { mutableStateOf<Long?>(null) }
    var duration by rememberSaveable { mutableStateOf<Int?>(5) }
    var cycle by rememberSaveable { mutableStateOf<Int?>(28) }
    val (notifications, askNotifications) = rememberNotificationPermission()
    val (exact, askExact) = rememberExactAlarms()
    BackHandler(step > 0) { step-- }

    fun finish() {
        val start = lastStart?.let(LocalDate::ofEpochDay)
        val length = duration
        val chosenMode = mode
        val typicalCycle = cycle
        context.write {
            if (start != null) {
                val today = LocalDate.now()
                (0 until (length ?: 5)).map { start.plusDays(it.toLong()) }
                    .filter { !it.isAfter(today) }.forEach { setPeriodDay(it, true) }
            }
            updateSettings { it.copy(onboardingDone = true, mode = chosenMode, typicalPeriod = length, typicalCycle = typicalCycle) }
        }
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        if (step > 0) Row(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            LinearProgressIndicator({ step / (STEPS - 1f) }, Modifier.weight(1f).height(6.dp), strokeCap = StrokeCap.Round,
                gapSize = 0.dp, drawStopIndicator = {})
            Text("$step de ${STEPS - 1}", Modifier.padding(start = 12.dp), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                    0 -> Welcome()
                    1 -> {
                        Question("¿Para qué quieres usar MIA?", "Puedes cambiarlo cuando quieras en Ajustes.")
                        Group { ModePicker(mode) { mode = it } }
                    }
                    2 -> {
                        Question("¿Cuándo empezó tu última regla?", "Si no lo recuerdas, no pasa nada: puedes marcarla después en el calendario.")
                        LastPeriod(lastStart) { lastStart = it }
                    }
                    3 -> {
                        Question("¿Cuántos días suele durar tu regla?", "Una aproximación vale. MIA irá aprendiendo de lo que registres.")
                        BigStepper(duration, 1..14, 5, "días") { duration = it }
                    }
                    4 -> {
                        Question("¿Y tu ciclo completo?", "Desde el primer día de una regla hasta el día antes de la siguiente. Lo habitual es entre 21 y 35 días.")
                        BigStepper(cycle, 15..90, 28, "días") { cycle = it }
                    }
                    else -> {
                        Question("¿Te avisamos?", "Para recordarte cuándo se acerca la regla o cuándo toca apuntar el día.")
                        Group {
                            PermissionRow(Icons.Rounded.Notifications, "Notificaciones", notifications, "Permitir", askNotifications)
                            RowDivider()
                            PermissionRow(Icons.Rounded.AlarmOn, "Avisos a su hora", exact, "Permitir", askExact)
                        }
                        Disclaimer(FERTILE_WARNING)
                    }
                }
            }
        }
        Surface(color = MaterialTheme.colorScheme.surface) {
            Row(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                if (step > 0) TextButton({ step-- }, Modifier.heightIn(min = 48.dp)) { Text("Atrás") }
                Spacer(Modifier.weight(1f))
                if (step in 2..4) TextButton({
                    when (step) { 2 -> lastStart = null; 3 -> duration = null; 4 -> cycle = null }
                    step++
                }, Modifier.heightIn(min = 48.dp)) { Text("No lo sé") }
                Spacer(Modifier.width(8.dp))
                Button(
                    { if (step < STEPS - 1) step++ else finish() },
                    Modifier.heightIn(min = 56.dp).widthIn(min = 140.dp),
                    enabled = step != 2 || lastStart != null,
                ) {
                    Text(when (step) { 0 -> "Empezar"; STEPS - 1 -> "Listo"; else -> "Siguiente" }, style = MaterialTheme.typography.titleMedium)
                }
            }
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
        Icons.Rounded.CloudOff to "Sin cuenta, sin anuncios y sin internet",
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
            value?.let { "$it $unit" } ?: "No lo sé", "Duración", big = true,
            canMinus = value == null || value > range.first, canPlus = value == null || value < range.last,
            onMinus = { onChange(((value ?: start) - 1).coerceIn(range)) },
            onPlus = { onChange(if (value == null) start else (value + 1).coerceIn(range)) },
        )
    }
}

@Composable
private fun PermissionRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, granted: Boolean, action: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        IconBadge(icon, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        if (granted) Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.tertiary)
            Text(" Listo", color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.labelLarge)
        } else FilledTonalButton(onClick) { Text(action) }
    }
}
