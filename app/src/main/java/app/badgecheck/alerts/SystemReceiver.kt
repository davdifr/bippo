package app.badgecheck.alerts

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.badgecheck.duringBackup
import app.badgecheck.runInBackground

/** After a reboot, a clock change, an app update or permission for exact alarms, sets the geofence and the alarms again. */
class SystemReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Holds after a restore too: the alarm recreates alerts and geofence on its own.
        if (context.duringBackup) return retryAfterBackup(context, alarmIntent(context))
        val rebooted = intent.action == Intent.ACTION_BOOT_COMPLETED
        runInBackground(context) {
            activatePerimeter()
            sync { rebooted }
        }
    }
}
