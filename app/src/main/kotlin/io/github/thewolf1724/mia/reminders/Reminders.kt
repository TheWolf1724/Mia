package io.github.thewolf1724.mia.reminders

import kotlinx.coroutines.flow.MutableStateFlow
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import io.github.thewolf1724.mia.MiaApp
import io.github.thewolf1724.mia.core.Keys
import io.github.thewolf1724.mia.core.outlook
import io.github.thewolf1724.mia.data.BackupCodec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

object Reminders {
    internal const val ACTION_NEXT = "io.github.thewolf1724.mia.NEXT"
    internal const val ACTION_LATER = "io.github.thewolf1724.mia.LATER"
    internal const val EXTRA_SLOT = "slot"
    internal const val ACTION_SNOOZE = "io.github.thewolf1724.mia.SNOOZED"
    private const val PREFS = "reminders"
    private const val PENDING = "pending"
    private const val HANDLED = "handled"
    private const val LATER = "later"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private var observing = false

    fun init(context: Context) {
        val app = context.applicationContext
        Notifications.createChannel(app)
        if (observing) return
        observing = true
        scope.launch {
            // Sin registros: un fallo aquí no debe tumbar la app ni volcar datos de salud.
            runCatching {
                val repo = (app as MiaApp).repository
                // Hasta el final del rango admitido: así un registro de un día posterior al arranque también reprograma.
                combine(
                    repo.settings, repo.periodDays, repo.customReminders,
                    repo.entries(LocalDate.now().minusDays(90), BackupCodec.MAX_DATE), repo.categories,
                ) { _, _, _, _, _ -> }.collectLatest {
                    delay(500)
                    reschedule(app)
                }
            }
        }
    }

    fun reschedule(context: Context) {
        val app = context.applicationContext
        scope.launch { runCatching { update(app) } }
    }

    internal fun async(receiver: BroadcastReceiver, onFailure: () -> Unit = {}, block: suspend () -> Unit) {
        val pending = receiver.goAsync()
        scope.launch {
            try {
                // goAsync da ~10 s: si la base no abre (Keystore averiado) no se cuelga el receptor.
                runCatching { withTimeout(9_000) { block() } }.onFailure { onFailure() }
            } finally {
                pending.finish()
            }
        }
    }

    internal suspend fun snapshot(context: Context, today: LocalDate = LocalDate.now()): Snapshot {
        val repo = (context.applicationContext as MiaApp).repository
        // Misma fecha prevista que muestra la UI (fijada al final de la última regla, no se desplaza con el retraso).
        val outlook = repo.outlook(today).first()
        val current = outlook.forecast
        // Con un test de embarazo positivo reciente no se insiste con la regla.
        val positive = repo.options.first().firstOrNull { it.key == Keys.PREGNANCY_POSITIVE }?.id
        val tested = positive != null && repo.entries(today.minusDays(14), today).first().any { it.optionId == positive }
        val expected = outlook.expectedPeriod.takeUnless { tested }
        val entries = repo.entries(today, today).first()
        val flowId = repo.categories.first().firstOrNull { it.key == Keys.FLOW }?.id
        return Snapshot(
            settings = repo.settings.first(),
            periodDays = repo.periodDays.first(),
            expectedPeriod = expected,
            fertileStarts = (current.upcoming.mapNotNull { it.fertile?.from } + listOfNotNull(current.currentFertile?.from)).toSet(),
            loggedDays = entries.map { it.date }.toSet(),
            flowDays = entries.filter { it.categoryId == flowId }.map { it.date }.toSet(),
            custom = repo.customReminders.first(),
        )
    }

    /** Programa la siguiente alarma y retira los avisos que ya no tienen sentido. */
    internal suspend fun update(context: Context) = mutex.withLock {
        val now = LocalDateTime.now()
        val s = snapshot(context)
        Notifications.cancelObsolete(context, s, now.toLocalDate())
        restoreSnoozes(context)
        val prefs = prefs(context)
        // Una alarma inexacta aún sin entregar no debe perderse al reprogramar.
        val missed = prefs.getString(PENDING, null)?.let(LocalDateTime::parse)?.takeIf {
            !it.isAfter(now) && // también si el móvil estuvo apagado desde un día anterior
                prefs.getString(HANDLED, null)?.let(LocalDateTime::parse)?.isBefore(it) != false &&
                alertsBetween(s, it, now).isNotEmpty()
        }
        val next = missed ?: nextSlot(s, now)
        if (next == null) {
            alarms(context).cancel(alarmIntent(context, ACTION_NEXT, null))
            prefs.edit().remove(PENDING).apply()
        } else {
            setAlarm(context, ACTION_NEXT, next)
            prefs.edit().putString(PENDING, next.toString()).apply()
        }
        changes.value++
        prefs.getString(LATER, null)?.let(LocalDateTime::parse)?.let {
            if (it.toLocalDate() >= now.toLocalDate() && s.periodPending(now.toLocalDate()) != null) setAlarm(context, ACTION_LATER, it)
            else cancelLater(context)
        }
    }

    /** «Borrar todo»: fuera avisos visibles, alarmas y lo anotado sobre ellos. */
    internal fun forget(context: Context) {
        context.getSystemService(android.app.NotificationManager::class.java).cancelAll()
        alarms(context).cancel(alarmIntent(context, ACTION_NEXT, null))
        cancelLater(context)
        prefs(context).edit().clear().apply()
    }

    /** Si un aviso no se pudo preparar, se repite ese mismo dentro de un cuarto de hora. */
    internal fun retry(context: Context, failed: Intent) {
        runCatching {
            val again = Intent(context, AlarmReceiver::class.java).setAction(failed.action).putExtras(failed)
            val intent = PendingIntent.getBroadcast(
                context, failed.getLongExtra(ActionReceiver.EXTRA_ID, 0).toInt(), again,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            alarms(context).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 15 * 60_000, intent)
        }
    }

    /** Cambia cada vez que se reprograma: la pantalla de avisos se refresca con ello. */
    val changes = MutableStateFlow(0)

    private const val SNOOZED = "snoozed."

    /** Repite un recordatorio propio dentro de una hora, aunque el móvil se reinicie entretanto. */
    internal fun snooze(context: Context, id: Long) {
        val at = System.currentTimeMillis() + 3_600_000
        prefs(context).edit().putLong(SNOOZED + id, at).apply()
        setSnooze(context, id, at)
    }

    internal fun snoozeDone(context: Context, id: Long) = prefs(context).edit().remove(SNOOZED + id).apply()

    private fun setSnooze(context: Context, id: Long, at: Long) {
        val intent = PendingIntent.getBroadcast(
            context, id.toInt(),
            Intent(context, AlarmReceiver::class.java).setAction(ACTION_SNOOZE).putExtra(ActionReceiver.EXTRA_ID, id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val manager = alarms(context)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms())
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
    }

    private fun restoreSnoozes(context: Context) {
        prefs(context).all.forEach { (key, value) ->
            val id = key.removePrefix(SNOOZED).toLongOrNull()
            if (key.startsWith(SNOOZED) && id != null && value is Long) setSnooze(context, id, maxOf(value, System.currentTimeMillis()))
        }
    }

    /** Próximo aviso programado, para que se pueda comprobar. */
    fun next(context: Context): LocalDateTime? = prefs(context).getString(PENDING, null)?.let(LocalDateTime::parse)

    /** Aviso de prueba, con la misma privacidad que los reales. */
    fun test(context: Context, discreet: Boolean) =
        Notifications.show(context, Alert.Custom(0, "Aviso de prueba"), discreet, actions = false)

    internal fun markHandled(context: Context, at: LocalDateTime) =
        prefs(context).edit().putString(HANDLED, at.toString()).apply()

    internal fun remindLater(context: Context, at: LocalDateTime) {
        prefs(context).edit().putString(LATER, at.toString()).apply()
        setAlarm(context, ACTION_LATER, at)
    }

    internal fun cancelLater(context: Context) {
        prefs(context).edit().remove(LATER).apply()
        alarms(context).cancel(alarmIntent(context, ACTION_LATER, null))
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun alarms(context: Context) = context.getSystemService(AlarmManager::class.java)

    private fun alarmIntent(context: Context, action: String, slot: LocalDateTime?): PendingIntent =
        PendingIntent.getBroadcast(
            context, 0,
            Intent(context, AlarmReceiver::class.java).setAction(action).putExtra(EXTRA_SLOT, slot?.toString()),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun setAlarm(context: Context, action: String, at: LocalDateTime) {
        val manager = alarms(context)
        val millis = at.atZone(ZoneId.systemDefault()).toInstant().coerceAtLeast(Instant.now()).toEpochMilli()
        val intent = alarmIntent(context, action, at)
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()
        if (exact) manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, intent)
        else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, intent)
    }
}
