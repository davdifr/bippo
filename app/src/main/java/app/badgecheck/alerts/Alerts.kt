package app.badgecheck.alerts

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import app.badgecheck.R
import app.badgecheck.domain.AlertType
import app.badgecheck.domain.BadgeAction
import app.badgecheck.domain.WATER_LATER_MINUTES
import app.badgecheck.domain.WorkMode
import app.badgecheck.domain.Workday
import app.badgecheck.domain.text
import app.badgecheck.ui.MainActivity
import java.time.LocalDateTime
import java.time.ZoneId

private const val EXIT_CHANNEL = "uscita"
private const val HEADS_UP_CHANNEL = "preavviso"
private const val ENTRY_CHANNEL = "ingresso"
private const val WATER_CHANNEL = "bere"

/** The first one was silent, and Android never lets an app make a channel louder: it needs a new one. */
private const val SILENT_WATER_CHANNEL = "acqua"
private const val LATE_ID = 100
private const val WATER_ID = 101
private const val MOOD_WINDOW_MS = 10 * 60_000L

/** An old reminder to drink is only clutter. */
private const val WATER_TIMEOUT_MS = 60 * 60_000L

/** The questions that can be snoozed. */
enum class Question(val text: String, val channel: String) {
    ENTRY("Hai timbrato l’ingresso?", ENTRY_CHANNEL),
    CLOCK_OUT("Hai timbrato l’uscita?", EXIT_CHANNEL),
    AWAY("Sei uscito senza timbrare?", EXIT_CHANNEL),
    END_OF_WORK("Hai finito di lavorare?", EXIT_CHANNEL),
    ;

    /** Name of the intent action; the prefix keeps it apart from the button actions, such as CLOCK_OUT. */
    val snoozeAction = "snooze_$name"
}

/**
 * On time only if the user allows it, with the "Alarms & reminders" permission or by leaving the app out of
 * battery optimisation. Otherwise Android can hold it back for up to an hour.
 */
@SuppressLint("MissingPermission")
fun AlarmManager.wakeUpAt(epochMillis: Long, intent: PendingIntent) = if (canScheduleExactAlarms()) {
    setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, epochMillis, intent)
} else {
    setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, epochMillis, intent)
}

/** Alarms and notifications. There is one alarm for the working day, one for the mascot and one for the water: a new one replaces the previous one. */
class Alerts(private val context: Context) {
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java).apply {
        createNotificationChannels(
            listOf(
                NotificationChannel(ENTRY_CHANNEL, "Avviso di ingresso", NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel(EXIT_CHANNEL, "Avviso di uscita", NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel(HEADS_UP_CHANNEL, "Preavviso e promemoria", NotificationManager.IMPORTANCE_DEFAULT),
                // Heard, like the other reminders, but it does not come over what is on screen: it comes several times a day.
                NotificationChannel(WATER_CHANNEL, "Promemoria per bere", NotificationManager.IMPORTANCE_DEFAULT),
            ),
        )
        deleteNotificationChannel(SILENT_WATER_CHANNEL)
    }

    /** The mascot can wait, unless [onTime]: it does not wake the phone, it updates when the screen comes back on. */
    @SuppressLint("MissingPermission")
    fun scheduleMood(moment: LocalDateTime, onTime: Boolean) {
        val intent = pendingIntent(AlertsReceiver.MOOD)
        if (onTime && alarms.canScheduleExactAlarms()) {
            alarms.setExact(AlarmManager.RTC, epochMillis(moment), intent)
        } else {
            alarms.setWindow(AlarmManager.RTC, epochMillis(moment), MOOD_WINDOW_MS, intent)
        }
    }

    /**
     * Null turns it off. If then it [asks] to drink the phone is woken as for the working day, or the reminder would only
     * come once the screen is back on. Otherwise, like the mood, it waits for someone to be there to see it.
     */
    fun scheduleWater(moment: LocalDateTime?, asks: Boolean) {
        val intent = pendingIntent(AlertsReceiver.WATER)
        when {
            moment == null -> alarms.cancel(intent)
            asks -> alarms.wakeUpAt(epochMillis(moment), intent)
            else -> alarms.setWindow(AlarmManager.RTC, epochMillis(moment), MOOD_WINDOW_MS, intent)
        }
    }

    fun showWater(glasses: Int, goal: Int) = publish(
        WATER_ID,
        base(WATER_CHANNEL)
            .setContentTitle("Ora di bere")
            .setContentText("Oggi sei a $glasses di $goal bicchieri.")
            .setTimeoutAfter(WATER_TIMEOUT_MS)
            .addAction(action("Bevuto", AlertsReceiver.WATER_DRUNK))
            .addAction(action("Tra $WATER_LATER_MINUTES minuti", AlertsReceiver.WATER_LATER)),
    )

    fun cancelWater() = notifications.cancel(WATER_ID)

    fun schedule(moment: LocalDateTime) = alarms.wakeUpAt(epochMillis(moment), pendingIntent(AlertsReceiver.ALARM))

    private fun epochMillis(moment: LocalDateTime) = moment.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** [workday] is null only for the morning question. */
    fun show(workday: Workday?, type: AlertType, arrivalActive: Boolean = true) {
        val fromHome = workday?.mode == WorkMode.REMOTE
        val end = workday?.expectedEnd?.toLocalTime()?.text()
        val away = workday?.awaySince
        val notification = when (type) {
            AlertType.MORNING -> base(ENTRY_CHANNEL)
                .setContentTitle("Oggi lavori da casa?")
                .setContentText(
                    if (arrivalActive) {
                        "Non risulta ancora nessuna entrata."
                    } else {
                        "Posizione non disponibile: l’arrivo non viene rilevato."
                    },
                )
                .addAction(action("Smart working", BadgeAction.REMOTE.name))
                .addAction(action("Assente", BadgeAction.ABSENT.name))

            AlertType.ARRIVAL -> question(Question.ENTRY)
                .setContentText(
                    if (workday!!.arrivedOnVacation) {
                        "In sede dalle ${workday.arrival!!.text()}, ma oggi risulti in ferie."
                    } else {
                        "In sede dalle ${workday.clockIn!!.text()}."
                    },
                )
                .addAction(action("Timbrato", BadgeAction.CLOCK_IN.name))
                .addAction(action("Rimanda", Question.ENTRY.snoozeAction))

            AlertType.HEADS_UP -> base(HEADS_UP_CHANNEL)
                .setContentTitle(if (fromHome) "Fine lavoro alle $end" else "Uscita alle $end")
                .setContentText(if (fromHome) "Manca poco alla fine della giornata." else "Ricordati di timbrare.")

            AlertType.AWAY -> question(Question.AWAY)
                .setContentText("Hai lasciato la sede alle ${away!!.text()}.")
                .addAction(action("Timbrato alle ${away.text()}", BadgeAction.CLOCK_OUT_AT_EXIT.name))
                .addAction(action("Ancora al lavoro", AlertsReceiver.STILL_WORKING))

            AlertType.CLOCK_OUT -> if (away != null) {
                question(Question.AWAY)
                    .setContentText("Hai lasciato la sede alle ${away.text()}.")
                    .addAction(action("Timbrato alle ${away.text()}", BadgeAction.CLOCK_OUT_AT_EXIT.name))
                    .addAction(action("Rimanda", Question.AWAY.snoozeAction))
            } else {
                val question = if (fromHome) Question.END_OF_WORK else Question.CLOCK_OUT
                question(question)
                    .setContentText("${if (fromHome) "Fine prevista" else "Uscita prevista"}: $end")
                    .addAction(action(if (fromHome) "Finito" else "Timbrato", BadgeAction.CLOCK_OUT.name))
                    .addAction(action("Rimanda", question.snoozeAction))
            }
        }
        publish(type.ordinal, notification)
    }

    /** Second step of the snooze action: Android allows only three buttons per notification. */
    fun showSnoozeOptions(question: Question) = publish(
        (if (question == Question.ENTRY) AlertType.ARRIVAL else AlertType.CLOCK_OUT).ordinal,
        question(question)
            .setContentText("Ricordamelo tra:")
            .setOnlyAlertOnce(true)
            .addAction(action("15 minuti", BadgeAction.SNOOZE_15.name))
            .addAction(action("30 minuti", BadgeAction.SNOOZE_30.name))
            .addAction(action("1 ora", BadgeAction.SNOOZE_60.name)),
    )

    /** The saved time is when the button was tapped: if that is far from the arrival, offers to correct it. */
    fun showLateClockIn(workday: Workday) {
        val arrival = workday.arrival!!.text()
        publish(
            LATE_ID,
            base(HEADS_UP_CHANNEL)
                .setContentTitle("Entrata registrata alle ${workday.clockIn!!.text()}")
                .setContentText("Eri in sede dalle $arrival.")
                .addAction(action("Usa $arrival", BadgeAction.USE_ARRIVAL.name)),
        )
    }

    /** Clock-out tapped late: tells which time was saved, so it can be corrected from Today. */
    fun showOfficeExit(workday: Workday) = publish(
        LATE_ID,
        base(HEADS_UP_CHANNEL)
            .setContentTitle("Uscita registrata alle ${workday.clockOut!!.text()}")
            .setContentText("È l’ora in cui hai lasciato la sede. Tocca per correggerla.")
            .setAutoCancel(true),
    )

    fun cancelLate() = notifications.cancel(LATE_ID)

    fun cancelAllExcept(current: AlertType?) =
        AlertType.entries.filter { it != current }.forEach { notifications.cancel(it.ordinal) }

    private fun question(question: Question) = base(question.channel).setContentTitle(question.text)

    private fun base(channel: String) = Notification.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_notification)
        .setColor(context.getColor(R.color.accent))
        .setCategory(Notification.CATEGORY_REMINDER)
        .setVisibility(Notification.VISIBILITY_PUBLIC)
        .setContentIntent(
            PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
            ),
        )

    private fun action(label: String, action: String) =
        Notification.Action.Builder(null as Icon?, label, pendingIntent(action)).build()

    private fun pendingIntent(action: String) = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, AlertsReceiver::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun publish(id: Int, notification: Notification.Builder) {
        val permission = context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
        if (permission == PackageManager.PERMISSION_GRANTED) notifications.notify(id, notification.build())
    }
}
