package io.github.thewolf1724.mia.reminders

import kotlinx.coroutines.flow.first
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.thewolf1724.mia.MiaApp
import java.time.LocalDate
import java.time.LocalDateTime

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Reminders.async(this, { Reminders.retry(context, intent) }) {
        val now = LocalDateTime.now()
        val s = Reminders.snapshot(context)
        val alerts = if (intent.action == Reminders.ACTION_SNOOZE) {
            val id = intent.getLongExtra(ActionReceiver.EXTRA_ID, 0)
            Reminders.snoozeDone(context, id)
            listOfNotNull(s.custom.firstOrNull { it.id == id && it.enabled }?.let { Alert.Custom(it.id, it.title) })
        } else if (intent.action == Reminders.ACTION_LATER) {
            Reminders.cancelLater(context)
            listOfNotNull(s.periodPending(now.toLocalDate()))
        } else {
            val slot = intent.getStringExtra(Reminders.EXTRA_SLOT)?.let(LocalDateTime::parse) ?: now
            Reminders.markHandled(context, now)
            alertsBetween(s, slot, now)
        }
        // SEC-AUTH-05: con el bloqueo de MIA activado, los avisos siempre son discretos.
        val discreet = s.settings.discreetNotifications || s.settings.lockEnabled
        // Sus botones escriben datos: con el bloqueo de MIA hay que entrar en la app.
        alerts.forEach { Notifications.show(context, it, discreet, actions = !s.settings.lockEnabled) }
        Reminders.update(context)
    }
}

class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Reminders.async(this) {
        val repo = (context.applicationContext as MiaApp).repository
        val today = LocalDate.now()
        // El día al que se refería el aviso, aunque se responda más tarde.
        val asked = intent.getLongExtra(EXTRA_DATE, today.toEpochDay()).let(LocalDate::ofEpochDay)
        if (intent.action == DONE || intent.action == SNOOZE) { // no tocan datos
            val id = intent.getLongExtra(EXTRA_ID, 0)
            Notifications.cancelCustom(context, id)
            if (intent.action == SNOOZE) Reminders.snooze(context, id)
            return@async
        }
        // Un aviso mostrado antes de activar el bloqueo conserva sus botones: ya no escriben.
        if (repo.settings.first().lockEnabled) {
            Notifications.cancelPeriod(context)
            return@async
        }
        when (intent.action) {
            YES -> repo.setPeriodDay(asked, true)
            NOT_YET -> repo.updateSettings { it.copy(periodSnoozedUntil = maxOf(asked, it.periodSnoozedUntil ?: asked)) }
            LATER -> Reminders.remindLater(context, laterSlot(LocalDateTime.now()))
            SILENCE -> {
                val until = (Reminders.snapshot(context).expectedPeriod ?: today).plusDays(MAX_LATE_DAYS)
                repo.updateSettings { it.copy(periodSnoozedUntil = maxOf(until, today)) }
            }
        }
        if (intent.action != LATER) Reminders.cancelLater(context)
        Notifications.cancelPeriod(context)
        Reminders.update(context)
        repo.saveSnapshot()
    }

    internal companion object {
        const val EXTRA_DATE = "date"
        const val EXTRA_ID = "id"
        const val DONE = "io.github.thewolf1724.mia.DONE"
        const val SNOOZE = "io.github.thewolf1724.mia.SNOOZE"
        const val YES = "io.github.thewolf1724.mia.YES"
        const val NOT_YET = "io.github.thewolf1724.mia.NOT_YET"
        const val LATER = "io.github.thewolf1724.mia.REMIND_LATER"
        const val SILENCE = "io.github.thewolf1724.mia.SILENCE"
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Reminders.async(this) { Reminders.update(context) }
}
