package ca.goattees.northstream

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import ca.goattees.northstream.data.ReminderAlarms
import ca.goattees.northstream.data.SettingsStore
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Boot receiver (plan §8.3): launches MainActivity on boot ONLY if the
 * DataStore startup setting is on (default Off).
 *
 * This is an app launch, not a launcher replacement — NorthStream never
 * becomes the home screen. Fire TV OS may restrict automatic startup for
 * third-party apps; the setting text in Settings says so, and the app does
 * not retry aggressively or interfere with system startup.
 *
 * Alarms do not survive a reboot, so pending show-reminder alarms are
 * re-scheduled here on every boot, whether or not the app auto-launches
 * (v0.5.0).
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        runCatching {
            ReminderAlarms.rescheduleAll(context.applicationContext)
        }
        val startOnBoot = runBlocking {
            withTimeoutOrNull(3_000) {
                SettingsStore(context.applicationContext).isStartOnBootEnabled()
            } ?: false
        }
        if (!startOnBoot) return
        val launch = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(launch)
    }
}
