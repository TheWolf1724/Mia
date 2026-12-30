package io.github.thewolf1724.mia

import android.app.Application
import io.github.thewolf1724.mia.core.MiaRepository
import io.github.thewolf1724.mia.data.createRepository
import io.github.thewolf1724.mia.reminders.Reminders
import io.github.thewolf1724.mia.update.UpdateReceiver

class MiaApp : Application() {
    val repository: MiaRepository by lazy { createRepository(this) }

    override fun onCreate() {
        super.onCreate()
        Reminders.init(this)
        UpdateReceiver.schedule(this)
    }
}
