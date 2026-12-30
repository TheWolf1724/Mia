package io.github.thewolf1724.mia.reminders

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import io.github.thewolf1724.mia.R
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

internal object Notifications {
    private const val CHANNEL = "reminders"
    private const val PERIOD = 1
    private const val SOON = 2
    private const val FLOW = 3
    private const val DAILY = 4
    private const val FERTILE = 5
    private const val CUSTOM = 1000

    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)

    fun createChannel(context: Context) = manager(context).createNotificationChannel(
        NotificationChannel(CHANNEL, "Recordatorios", NotificationManager.IMPORTANCE_DEFAULT),
    )

    fun cancelCustom(context: Context, id: Long) = manager(context).cancel(CUSTOM + id.toInt())

    fun cancelPeriod(context: Context) = manager(context).cancel(PERIOD)

    fun cancelObsolete(context: Context, s: Snapshot, today: LocalDate) {
        val m = manager(context)
        if (s.periodPending(today) == null) m.cancel(PERIOD)
        if (today in s.periodDays) m.cancel(SOON)
        if (!s.flowPending(today)) m.cancel(FLOW)
        if (today in s.loggedDays) m.cancel(DAILY)
    }

    fun show(context: Context, alert: Alert, discreet: Boolean, actions: Boolean) {
        val (id, title, text) = when (alert) {
            Alert.PeriodSoon -> Triple(SOON, "Regla a la vista", "Según la estimación, se acerca tu regla.")
            Alert.PeriodDue -> Triple(PERIOD, "¿Te ha venido la regla?", "Hoy es el día previsto. Es una estimación.")
            Alert.PeriodLate -> Triple(PERIOD, "¿Alguna novedad con la regla?", "Cuando llegue, márcala. Las fechas pueden variar.")
            Alert.FlowMissing -> Triple(FLOW, "Flujo de hoy", "¿Quieres anotar cómo ha sido hoy?")
            Alert.Daily -> Triple(DAILY, "Tu registro de hoy", "Anota cómo te encuentras.")
            Alert.Fertile -> Triple(FERTILE, "Ventana fértil estimada", "Empieza hoy. Es una estimación, no un método anticonceptivo.")
            is Alert.Custom -> Triple(CUSTOM + alert.id.toInt(), alert.title, "Tu recordatorio")
        }
        val neutralText = if (id == PERIOD) "¿Alguna novedad hoy?" else "Tienes un recordatorio"
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE)
        }
        fun builder(t: String, body: String) = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(t)
            .setContentText(body)
            .setContentIntent(open)
            .setAutoCancel(true)
            // Un aviso de hoy deja de tener sentido mañana.
            .setTimeoutAfter(Duration.between(LocalDateTime.now(), LocalDate.now().plusDays(1).atStartOfDay()).toMillis())

        val notification = builder(if (discreet) "MIA" else title, if (discreet) neutralText else text)
        if (discreet) {
            notification.setVisibility(Notification.VISIBILITY_SECRET)
        } else {
            notification.setVisibility(Notification.VISIBILITY_PRIVATE)
                .setPublicVersion(builder("MIA", "Tienes un recordatorio").build())
        }
        fun action(label: String, name: String) = notification.addAction(
            Notification.Action.Builder(
                null, label,
                PendingIntent.getBroadcast(
                    context, 0,
                    Intent(context, ActionReceiver::class.java).setAction(name)
                        .putExtra(ActionReceiver.EXTRA_DATE, LocalDate.now().toEpochDay()),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            ).apply {
                // Las acciones escriben datos: con el móvil bloqueado, Android pide desbloquearlo antes.
                if (Build.VERSION.SDK_INT >= 31) setAuthenticationRequired(true)
            }.build(),
        )
        if (actions && alert == Alert.PeriodDue) {
            action(if (discreet) "Sí" else "Sí, me ha venido", ActionReceiver.YES)
            action("Todavía no", ActionReceiver.NOT_YET)
            action("Recordar luego", ActionReceiver.LATER)
        }
        if (actions && alert == Alert.PeriodLate) {
            action(if (discreet) "Sí" else "Sí, me ha venido", ActionReceiver.YES)
            action("Silenciar", ActionReceiver.SILENCE)
        }
        if (actions && alert is Alert.Custom && alert.id > 0) {
            fun own(label: String, name: String) = notification.addAction(
                Notification.Action.Builder(
                    null, label,
                    PendingIntent.getBroadcast(
                        context, id,
                        Intent(context, ActionReceiver::class.java).setAction(name).putExtra(ActionReceiver.EXTRA_ID, alert.id),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    ),
                ).build(),
            )
            own("Hecho", ActionReceiver.DONE)
            own("En 1 hora", ActionReceiver.SNOOZE)
        }
        manager(context).notify(id, notification.build())
    }
}
