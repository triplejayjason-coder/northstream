package ca.goattees.northstream.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Show reminders (v0.5.0): the alarm side.
 *
 * The guaranteed path is the in-app check while NorthStream is running
 * (MainActivity polls for due reminders). The alarm is the best-effort
 * background path: when a reminder is set, an AlarmManager alarm is
 * scheduled for its start time. If the app is closed then, the alarm
 * wakes this receiver, which marks the reminder fired — the app shows
 * it as missed the next time it opens. Fire OS background limits mean
 * the alarm may be delayed or may not fire at all while the app is
 * closed; the UI says so honestly, and a reminder is never claimed to
 * have alerted when it did not.
 *
 * Alarms do not survive a reboot: BootReceiver re-schedules every
 * pending reminder's alarm at boot.
 */
object ReminderAlarms {
    const val EXTRA_REMINDER_ID = "ca.goattees.northstream.REMINDER_ID"

    fun schedule(context: Context, reminder: Reminder) {
        val alarmManager =
            context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            reminder.startMs,
            pendingIntent(context, reminder.id)
        )
    }

    fun cancel(context: Context, reminderId: Int) {
        val alarmManager =
            context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(pendingIntent(context, reminderId))
    }

    /** Re-schedule every pending reminder's alarm (after a reboot). */
    fun rescheduleAll(context: Context) {
        val cache = ChannelCache(context.applicationContext)
        val now = System.currentTimeMillis()
        for (reminder in cache.getPendingReminders(now)) {
            runCatching { schedule(context.applicationContext, reminder) }
        }
    }

    private fun pendingIntent(context: Context, reminderId: Int): PendingIntent {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            putExtra(EXTRA_REMINDER_ID, reminderId)
        }
        return PendingIntent.getBroadcast(
            context,
            reminderId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

/** Alarm fired while the app was closed: mark the reminder fired so
 * the app shows it as missed next time it opens. No notification is
 * posted — Fire TV does not surface app notifications usefully, and
 * claiming an alert that the user never saw would be dishonest. */
class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(ReminderAlarms.EXTRA_REMINDER_ID, -1)
        if (id < 0) return
        runCatching {
            ChannelCache(context.applicationContext).markReminderFired(id)
        }
    }
}
