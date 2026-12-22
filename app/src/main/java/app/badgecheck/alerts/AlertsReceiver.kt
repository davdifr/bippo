package app.badgecheck.alerts

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.badgecheck.domain.BadgeAction
import app.badgecheck.duringBackup
import app.badgecheck.runInBackground

private const val BACKUP_WAIT_MS = 60_000L

fun alarmIntent(context: Context): Intent =
    Intent(context, AlertsReceiver::class.java).setAction(AlertsReceiver.ALARM)

/** A backup takes a few seconds: the same broadcast comes back in a minute, once the app has fully started. */
@SuppressLint("MissingPermission") // USE_EXACT_ALARM is granted at install time.
fun retryAfterBackup(context: Context, intent: Intent) {
    val retryIntent = PendingIntent.getBroadcast(
        context, 1, Intent(intent), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    context.getSystemService(AlarmManager::class.java).setExactAndAllowWhileIdle(
        AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + BACKUP_WAIT_MS, retryIntent,
    )
}

/** Receives the alarm and the notification buttons. */
class AlertsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (context.duringBackup) return retryAfterBackup(context, intent)
        val name = intent.action
        val action = BadgeAction.entries.find { it.name == name }
        val question = Question.entries.find { it.snoozeAction == name }
        runInBackground(context) {
            when {
                name == ALARM -> onAlarm()
                name == MOOD -> sync()
                name == STILL_WORKING -> Alerts(context).cancelAllExcept(null)
                action != null -> record(action)
                question != null -> Alerts(context).showSnoozeOptions(question)
            }
        }
    }

    companion object {
        const val ALARM = "alarm"
        const val MOOD = "mood"
        const val STILL_WORKING = "still_working"
    }
}
