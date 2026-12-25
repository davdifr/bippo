package app.badgecheck.domain

import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.abs

data class DayButton(val label: String, val action: BadgeAction)

/** What the widget and the Today screen show: status, detail and only the actions useful right now. */
data class DayView(
    val title: String,
    val detail: String?,
    val buttons: List<DayButton>,
    /** Short versions, for the widget when space is tight. */
    val shortTitle: String = title,
    val shortDetail: String? = detail,
    /** Only while the day is open: the widget cares about when to leave, not about when you came in. */
    val highlight: Highlight? = null,
    /** It is time to leave. */
    val alert: Boolean = false,
    /** Clock-in and clock-out are both there: nothing left to do. */
    val isClosed: Boolean = false,
    /** A holiday or a day off with nothing recorded: the buttons are there for whoever works anyway, but none should call. */
    val dayOff: Boolean = false,
) {
    /** Everything in one sentence, for screen readers. */
    val description: String get() = "$title ${detail.orEmpty()}"
}

data class Highlight(val label: String, val time: String, val below: String, val shortBelow: String)

private val START_BUTTONS = listOf(
    DayButton("Entrata", BadgeAction.CLOCK_IN),
    DayButton("Smart working", BadgeAction.REMOTE),
)

val SNOOZE_BUTTONS = listOf(
    DayButton("+15", BadgeAction.SNOOZE_15),
    DayButton("+30", BadgeAction.SNOOZE_30),
    DayButton("+1h", BadgeAction.SNOOZE_60),
)

/** [prefs] tell which days are off: on those, with nothing recorded, the day is called by its name instead of "not clocked in". */
fun dayView(workday: Workday?, now: LocalDateTime, prefs: AppSettings = AppSettings()): DayView {
    val date = now.toLocalDate()
    val dayOff = prefs.dayOff(date)
    // Under the name of a holiday, what it is; a day off needs no explaining.
    val festive = "Festivo".takeIf { prefs.holiday(date) != null }
    val idle = dayOff ?: "Non timbrato"
    if (workday == null) return DayView(idle, festive, START_BUTTONS, shortTitle = shortHoliday(idle), dayOff = dayOff != null)
    val clockIn = workday.clockIn
    if (clockIn == null) {
        // Marked as a day off, it is one like those of the calendar: whoever works anyway can still clock in.
        val absent = workday.mode == WorkMode.ABSENT && !workday.isDayOff
        val title = if (absent) "Assente" else if (workday.isDayOff) DAY_OFF else idle
        val type = if (absent) absenceType(workday.note) else null
        val detail = if (workday.isDayOff) null else workday.note ?: festive.takeIf { !absent }
        return DayView(
            title = title,
            detail = detail,
            // No clocking on vacation or leave. Whoever works anyway edits the times, or answers the arrival alert.
            buttons = if (type != null) emptyList() else START_BUTTONS,
            shortTitle = if (type != null) "$title, $type" else shortHoliday(title),
            shortDetail = if (type != null) null else detail,
            dayOff = !absent && (dayOff != null || workday.isDayOff),
        )
    }

    val clockOut = workday.clockOut
    if (clockOut != null) {
        return DayView(
            title = "${clockIn.text()}–${clockOut.text()}",
            detail = "Totale ${duration(workday.total!!)}" + workday.balance?.let { ", saldo ${balance(it)}" }.orEmpty(),
            buttons = emptyList(),
            shortDetail = duration(workday.total!!) + workday.balance?.let { " (${balance(it)})" }.orEmpty(),
            isClosed = true,
        )
    }

    val fromHome = workday.mode == WorkMode.REMOTE
    val start = if (fromHome) "Da casa dalle ${clockIn.text()}" else "Entrato ${clockIn.text()}"
    val end = (if (fromHome) "Fine " else "Uscita ") + workday.expectedEnd!!.toLocalTime().text()
    if (workday.alertOngoing(now)) {
        return DayView(
            title = if (fromHome) "Hai finito di lavorare?" else "Timbra l’uscita",
            detail = "$start, ${end.lowercase()}",
            buttons = listOf(DayButton(if (fromHome) "Fine" else "Uscita", BadgeAction.CLOCK_OUT)) + SNOOZE_BUTTONS,
            shortTitle = if (fromHome) "Finito?" else "Uscita?",
            shortDetail = "Ore ${workday.expectedEnd!!.toLocalTime().text()}",
            alert = true,
        )
    }
    if (workday.needsConfirmation) {
        return DayView("In sede dalle ${clockIn.text()}", end, listOf(DayButton("Entrata", BadgeAction.CLOCK_IN)), "In sede ${clockIn.text()}")
    }
    val snoozeMinutes = workday.snoozedUntil?.let { ", avviso ${it.toLocalTime().text()}" }.orEmpty()
    val shortStart = if (fromHome) "Da casa ${clockIn.text()}" else start
    val shortAlert = workday.snoozedUntil?.let { "Avviso ${it.toLocalTime().text()}" }
    return DayView(
        title = start,
        detail = end + snoozeMinutes,
        buttons = listOf(DayButton(if (fromHome) "Fine" else "Uscita", BadgeAction.CLOCK_OUT)),
        shortTitle = shortStart,
        shortDetail = shortAlert ?: end,
        highlight = Highlight(
            if (fromHome) "Fine" else "Uscita",
            workday.expectedEnd!!.toLocalTime().text(),
            start + snoozeMinutes,
            shortAlert ?: shortStart,
        ),
    )
}

private val TIME = DateTimeFormatter.ofPattern("H:mm")

fun LocalTime.text(): String = format(TIME)

fun duration(minutes: Int): String = "%d:%02d".format(minutes / 60, minutes % 60)

fun balance(minutes: Int): String = (if (minutes < 0) "-" else "+") + duration(abs(minutes))
