package io.github.thewolf1724.mia.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

object Reminders { fun init(context: Context) {}; fun reschedule(context: Context) {} }
class AlarmReceiver : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) {} }
class ActionReceiver : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) {} }
class BootReceiver : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) {} }
