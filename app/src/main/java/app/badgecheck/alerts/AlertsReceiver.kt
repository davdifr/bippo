package app.badgecheck.alerts

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.badgecheck.badgeApp
import app.badgecheck.domain.BadgeAction
import app.badgecheck.duringBackup
import app.badgecheck.runInBackground

private const val BACKUP_WAIT_MS = 60_000L

fun alarmIntent(context: Context): Intent =
    Intent(context, AlertsReceiver::class.java).setAction(AlertsReceiver.ALARM)

/** A backup takes a few seconds: the same broadcast comes back in a minute, once the app has fully started. */
fun retryAfterBackup(context: Context, intent: Intent) {
    val retryIntent = PendingIntent.getBroadcast(
        context, 1, Intent(intent), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    context.getSystemService(AlarmManager::class.java).wakeUpAt(System.currentTimeMillis() + BACKUP_WAIT_MS, retryIntent)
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
                name == MOOD || name == WATER -> sync()
                name == WATER_DRUNK -> context.badgeApp.water.drink()
                name == WATER_LATER -> context.badgeApp.water.later()
                name == STILL_WORKING -> Alerts(context).cancelAllExcept(null)
                action != null -> record(action)
                question != null -> Alerts(context).showSnoozeOptions(question)
            }
        }
    }

    companion object {
        const val ALARM = "alarm"
        const val MOOD = "mood"
        const val WATER = "water"
        const val WATER_DRUNK = "water_drunk"
        const val WATER_LATER = "water_later"
        const val STILL_WORKING = "still_working"
    }
}
