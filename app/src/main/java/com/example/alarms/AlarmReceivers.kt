package com.example.alarms

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private fun BroadcastReceiver.async(block: suspend () -> Unit) {
    val pending = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        try { block() } catch (e: Exception) { android.util.Log.w("Alarms", "receiver failed: " + e.javaClass.simpleName) } finally { pending.finish() }
    }
}

/** Rings (notification with sound), snoozes or dismisses one alarm. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(AlarmScheduler.EXTRA_ID, -1L)
        if (id < 0) return
        when (intent.action) {
            AlarmScheduler.ACTION_FIRE -> async {
                val dao = AlarmDatabase.get(context).dao()
                val alarm = dao.getById(id) ?: return@async
                if (!alarm.enabled) return@async
                AlarmScheduler.showNotification(context, alarm)
                if (!intent.getBooleanExtra(AlarmScheduler.EXTRA_SNOOZED, false)) {
                    if (alarm.repeatMask != 0) AlarmScheduler.schedule(context, alarm)
                    else dao.setEnabled(id, false)
                }
            }
            AlarmScheduler.ACTION_SNOOZE -> {
                AlarmScheduler.dismiss(context, id)
                AlarmScheduler.snooze(context, id)
            }
            AlarmScheduler.ACTION_DONE -> AlarmScheduler.dismiss(context, id)
        }
    }
}

/** Sets all alarms again after a restart, an app update, a time or time zone change, or when exact alarms are allowed again. */
class AlarmRestoreReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        async { AlarmScheduler.rescheduleAll(context) }
    }
}
