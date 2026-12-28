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
import androidx.compose.foundation.layout.*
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
    if (!granted) Section("🔔 Las notificaciones están desactivadas") {
        Text("Sin permiso no podrás recibir avisos.")
        Button(ask) { Text("Permitir notificaciones") }
    }
    if (!exact) Section("⏰ Avisos puntuales") {
        Text("Android puede retrasar los avisos. Permite las alarmas exactas para que lleguen a su hora.")
        OutlinedButton(askExact) { Text("Permitir alarmas exactas") }
    }
}

@Composable
fun Onboarding() {
    val context = LocalContext.current
    var lastStart by rememberSaveable { mutableStateOf<Long?>(null) }
    var duration by rememberSaveable { mutableStateOf<Int?>(null) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val (notifications, askNotifications) = rememberNotificationPermission()
    val (exact, askExact) = rememberExactAlarms()

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("🌙 Hola, soy MIA", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
        Section("🔒 Todo se queda en tu móvil") {
            Text("Sin cuenta, sin anuncios y sin conexión a internet. Nadie más recibe tus datos.")
        }
        Section("¿Cuándo empezó tu última regla?") {
            Text("Opcional. Ayuda a hacer la primera estimación.")
            OutlinedButton({ picking = true }, Modifier.fillMaxWidth()) {
                Text(lastStart?.let { LocalDate.ofEpochDay(it).long() } ?: "Elegir fecha")
            }
            if (lastStart != null) TextButton({ lastStart = null }) { Text("No lo recuerdo") }
            OptionalStepper("¿Cuánto suele durar?", duration, 1..14, 5, "días", "No lo sé") { duration = it }
        }
        Section("🔔 Recordatorios") {
            Text("Para avisarte cuando se acerque la regla o toque registrar.")
            if (notifications) Text("✅ Notificaciones permitidas")
            else OutlinedButton(askNotifications, Modifier.fillMaxWidth()) { Text("Permitir notificaciones") }
            if (exact) Text("✅ Avisos a su hora")
            else OutlinedButton(askExact, Modifier.fillMaxWidth()) { Text("Permitir alarmas exactas") }
        }
        Text(FERTILE_WARNING, style = MaterialTheme.typography.bodySmall)
        Button(
            onClick = {
                val start = lastStart?.let(LocalDate::ofEpochDay)
                val length = duration
                context.write {
                    if (start != null) {
                        val today = LocalDate.now()
                        (0 until (length ?: 5)).map { start.plusDays(it.toLong()) }
                            .filter { !it.isAfter(today) }.forEach { setPeriodDay(it, true) }
                    }
                    updateSettings { it.copy(onboardingDone = true, typicalPeriod = length) }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Empezar") }
    }
    if (picking) DateDialog(lastStart?.let(LocalDate::ofEpochDay) ?: LocalDate.now(), { picking = false }) { lastStart = it.toEpochDay() }
}
