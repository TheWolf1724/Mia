package io.github.thewolf1724.mia.update

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.thewolf1724.mia.BuildConfig
import io.github.thewolf1724.mia.MiaApp
import io.github.thewolf1724.mia.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDateTime
import java.time.ZoneId

/** Alarma diaria (inexacta: no necesita permiso) que busca versiones nuevas aunque MIA esté cerrada. */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        schedule(context.applicationContext, afterRun = true)
        val pending = goAsync()
        MainScope().launch(Dispatchers.IO) {
            try {
                withTimeoutOrNull(9_000) {
                    val settings = (context.applicationContext as MiaApp).repository.settings.first()
                    if (!settings.updateCheck) return@withTimeoutOrNull
                    val info = runCatching { latestRelease() }.getOrNull() ?: return@withTimeoutOrNull
                    val newer = info.versionCode > BuildConfig.VERSION_CODE
                    prefs(context).edit().putLong("checked", System.currentTimeMillis()).putBoolean("current", !newer).apply()
                    if (newer) notify(context, info.versionName)
                }
            } finally {
                pending.finish()
            }
        }
    }

    private fun notify(context: Context, version: String) {
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE)
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        // Canal propio: se puede silenciar sin perder los recordatorios.
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Actualizaciones", NotificationManager.IMPORTANCE_LOW))
        val notification = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("MIA")
            .setContentText("Hay una versión nueva: $version")
            .setContentIntent(open)
            .setAutoCancel(true)
            .setVisibility(Notification.VISIBILITY_SECRET) // no revela en la pantalla de bloqueo que MIA está instalada
            .build()
        manager.notify(NOTIFICATION, notification)
    }

    companion object {
        private const val NOTIFICATION = 900_000

        private const val CHANNEL = "updates"

        private fun prefs(context: Context) = context.getSharedPreferences("update", Context.MODE_PRIVATE)

        /** Refleja el interruptor de Ajustes sin tener que abrir la base para saber si hay que despertar. */
        fun setEnabled(context: Context, enabled: Boolean) {
            prefs(context).edit().putBoolean("enabled", enabled).apply()
            schedule(context)
        }

        fun schedule(context: Context, afterRun: Boolean = false) {
            val intent = PendingIntent.getBroadcast(
                context, 0, Intent(context, UpdateReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val alarms = context.getSystemService(AlarmManager::class.java)
            if (!prefs(context).getBoolean("enabled", true)) return alarms.cancel(intent)
            val zone = ZoneId.systemDefault()
            val now = LocalDateTime.now()
            fun millis(at: LocalDateTime) = at.atZone(zone).toInstant().toEpochMilli()
            // Si falta la búsqueda de las 15:00 pasadas (móvil apagado, alarma aún sin entregar), en unos minutos.
            val pending = !afterRun && prefs(context).getLong("checked", 0) < millis(lastUpdateSlot(now))
            val at = if (pending) now.plusMinutes(5) else nextUpdateSlot(now)
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis(at), intent)
        }
    }
}
