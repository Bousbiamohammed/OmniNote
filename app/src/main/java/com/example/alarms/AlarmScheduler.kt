package com.example.alarms

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import java.text.DateFormat
import java.util.Date

/** Sets, cancels and shows alarms. Uses the system AlarmManager only; nothing runs in the background by itself. */
object AlarmScheduler {
    const val CHANNEL_ID = "omninote_alarms"
    const val ACTION_FIRE = "com.example.alarms.FIRE"
    const val ACTION_SNOOZE = "com.example.alarms.SNOOZE"
    const val ACTION_DONE = "com.example.alarms.DONE"
    const val EXTRA_ID = "alarm_id"
    const val EXTRA_SNOOZED = "snoozed"
    const val SNOOZE_MINUTES = 10
    private const val SNOOZE_OFFSET = 1_000_000

    /** True when exact alarms may be set (always before Android 12; needs the "Alarms & reminders" access after). */
    fun canScheduleExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return am.canScheduleExactAlarms()
    }

    fun notificationsAllowed(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    private fun fireIntent(context: Context, id: Long, snoozed: Boolean): PendingIntent {
        val i = Intent(context, AlarmReceiver::class.java).setAction(ACTION_FIRE).putExtra(EXTRA_ID, id).putExtra(EXTRA_SNOOZED, snoozed)
        val code = if (snoozed) id.toInt() + SNOOZE_OFFSET else id.toInt()
        return PendingIntent.getBroadcast(context, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun showIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun setAt(context: Context, triggerAt: Long, pi: PendingIntent) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        try {
            if (canScheduleExact(context)) {
                am.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAt, showIntent(context)), pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }
    }

    /** Sets the next ring of an enabled alarm; cancels it when disabled. Returns the trigger time or null. */
    fun schedule(context: Context, alarm: AlarmEntity, now: Long = System.currentTimeMillis()): Long? {
        if (!alarm.enabled) { cancel(context, alarm.id); return null }
        val at = AlarmTime.nextTrigger(alarm.hour, alarm.minute, alarm.repeatMask, now)
        setAt(context, at, fireIntent(context, alarm.id, false))
        return at
    }

    fun cancel(context: Context, id: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(fireIntent(context, id, false))
        am.cancel(fireIntent(context, id, true))
    }

    fun snooze(context: Context, id: Long, now: Long = System.currentTimeMillis()) {
        setAt(context, now + SNOOZE_MINUTES * 60_000L, fireIntent(context, id, true))
    }

    /** Re-sets every enabled alarm (after restart, app update, clock or time zone change). */
    suspend fun rescheduleAll(context: Context) {
        val all = AlarmDatabase.get(context).dao().getAllList()
        all.forEach { schedule(context, it) }
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val ch = NotificationChannel(CHANNEL_ID, "Alarms", NotificationManager.IMPORTANCE_HIGH)
        ch.description = "Alarms and reminders you set in OmniNote"
        ch.enableVibration(true)
        ch.setSound(
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        )
        nm.createNotificationChannel(ch)
    }

    fun showNotification(context: Context, alarm: AlarmEntity) {
        if (!notificationsAllowed(context)) return
        ensureChannel(context)
        fun action(a: String, code: Int) = PendingIntent.getBroadcast(
            context, alarm.id.toInt() * 10 + code,
            Intent(context, AlarmReceiver::class.java).setAction(a).putExtra(EXTRA_ID, alarm.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val cal = java.util.Calendar.getInstance().apply { set(java.util.Calendar.HOUR_OF_DAY, alarm.hour); set(java.util.Calendar.MINUTE, alarm.minute) }
        val timeText = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(cal.timeInMillis))
        val n = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(alarm.emoji + " " + alarm.title)
            .setContentText(timeText)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
            .setVibrate(longArrayOf(0, 400, 250, 400))
            .setAutoCancel(true)
            .setContentIntent(showIntent(context))
            .addAction(0, "Snooze $SNOOZE_MINUTES min", action(ACTION_SNOOZE, 1))
            .addAction(0, "Done", action(ACTION_DONE, 2))
            .build()
        try {
            NotificationManagerCompat.from(context).notify(alarm.id.toInt(), n)
        } catch (e: SecurityException) {
            // Permission revoked between the check and the call: nothing to show.
        }
    }

    fun dismiss(context: Context, id: Long) {
        NotificationManagerCompat.from(context).cancel(id.toInt())
    }
}
