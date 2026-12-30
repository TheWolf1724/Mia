package io.github.thewolf1724.mia

import io.github.thewolf1724.mia.ui.Session
import android.content.IntentFilter
import android.content.Intent
import android.content.Context
import android.content.BroadcastReceiver
import android.app.Application
import io.github.thewolf1724.mia.core.MiaRepository
import io.github.thewolf1724.mia.data.createRepository
import io.github.thewolf1724.mia.reminders.Reminders
import io.github.thewolf1724.mia.update.UpdateReceiver

class MiaApp : Application() {
    val repository: MiaRepository by lazy { createRepository(this) }

    override fun onCreate() {
        super.onCreate()
        // Apagar la pantalla bloquea siempre, aunque la actividad ya no exista o haya un selector abierto.
        registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                Session.unlocked = false
                Session.pickerSince = 0L
            }
        }, IntentFilter(Intent.ACTION_SCREEN_OFF))
        Reminders.init(this)
        UpdateReceiver.schedule(this)
    }
}
