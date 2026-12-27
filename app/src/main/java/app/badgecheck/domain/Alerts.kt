package app.badgecheck.domain

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.MonthDay

/** How often the clock-out alert comes back when ignored. */
const val REPEAT_MINUTES = 15L

/** Leaving the perimeter in the last hour alerts at once; earlier, only if you do not come back. */
private const val LAST_HOUR_MINUTES = 60L
private const val RETURN_MINUTES = 90L

data class Office(val latitude: Double, val longitude: Double)

data class AppSettings(
    val duration: Int = DEFAULT_DURATION,
    /** Whether [durations] applies. Turning it off keeps the values, so turning it back on loses nothing. */
    val durationByDay: Boolean = false,
    /** Only the days that differ from [duration]. */
    val durations: Map<DayOfWeek, Int> = emptyMap(),
    val headsUp: Boolean = true,
    val leadMinutes: Int = 5,
    val office: Office? = null,
    val radius: Int = 150,
    val workingDays: Set<DayOfWeek> = DayOfWeek.entries.toSet() - DayOfWeek.SATURDAY - DayOfWeek.SUNDAY,
    /** The day of the patron saint, a holiday only where one works: null until it is chosen. */
    val patron: MonthDay? = null,
    val morningQuestion: Boolean = true,
    val morningTime: LocalTime = LocalTime.of(9, 30),
    /** Whether the mascot has lunch while the day is open, between the two times. Hours and alerts do not depend on it. */
    val lunch: Boolean = true,
    val lunchStart: LocalTime = LocalTime.of(13, 0),
    val lunchEnd: LocalTime = LocalTime.of(14, 0),
    /** Null only until the first start has drawn one. */
    val mascot: MascotLook? = null,
    /** Bought with nuggets; the [hidden] ones are put away. */
    val owned: Set<Decoration> = emptySet(),
    val hidden: Set<Decoration> = emptySet(),
    /** Bought with nuggets too; those put away are left out of the rotation. */
    val pastimes: Set<Pastime> = emptySet(),
    val pastimesAway: Set<Pastime> = emptySet(),
    val lavaColor: LavaColor = LavaColor.PINK,
    /** Whether the mascot reminds to drink, between the two times. */
    val water: Boolean = false,
    /** Glasses a day, one of [WATER_GOALS]. */
    val waterGoal: Int = 6,
    val waterStart: LocalTime = LocalTime.of(9, 0),
    val waterEnd: LocalTime = LocalTime.of(19, 0),
    /** Which way the mascot walks when it goes for a drink. */
    val breakRoom: Side = Side.RIGHT,
    /** Id of the calendar to search for vacation and leave. */
    val calendar: Long? = null,
    /** Account and name of the same calendar: the id changes from one phone to another. */
    val calendarKey: String? = null,
) {
    fun durationOn(day: DayOfWeek): Int = durations[day]?.takeIf { durationByDay } ?: duration

    fun durationOn(date: LocalDate): Int = durationOn(date.dayOfWeek)

    fun withDuration(day: DayOfWeek, minutes: Int): AppSettings =
        copy(durations = if (minutes == duration) durations - day else durations + (day to minutes))

    fun isLunchtime(time: LocalTime): Boolean = lunch && time >= lunchStart && time < lunchEnd

    /** The holiday on [date], national or the patron saint's; null on an ordinary day. */
    fun holiday(date: LocalDate): String? = publicHoliday(date) ?: PATRON_DAY.takeIf { patron == MonthDay.from(date) }

    fun isWorkingDay(date: LocalDate): Boolean = date.dayOfWeek in workingDays && holiday(date) == null

    /** What to call [date] when nobody is expected to work: the holiday by its name, any other day off as such. Null on a working day. */
    fun dayOff(date: LocalDate): String? = holiday(date) ?: DAY_OFF.takeIf { date.dayOfWeek !in workingDays }
}

enum class AlertType { MORNING, ARRIVAL, HEADS_UP, AWAY, CLOCK_OUT }

val Workday.clockOutSnoozed: Boolean
    get() = expectedEnd?.let { snoozedUntil?.isAfter(it) } ?: false

/** When the clock-out alert rings: at the expected time, or at the one picked by snoozing. */
val Workday.alertTime: LocalDateTime? get() = if (clockOutSnoozed) snoozedUntil else expectedEnd

fun Workday.alertOngoing(now: LocalDateTime): Boolean =
    isOpen && !now.isBefore(alertTime)

/** The office was left in the last hour before the expected clock-out, or later. */
val Workday.leftInLastHour: Boolean
    get() = awaySince?.let { !date.atTime(it).isBefore(expectedEnd!!.minusMinutes(LAST_HOUR_MINUTES)) } ?: false

private data class AlertMoment(val moment: LocalDateTime, val type: AlertType)

/** The alerts of the day, without the clock-out repeats. */
private fun alertMoments(workday: Workday?, today: LocalDate, prefs: AppSettings): List<AlertMoment> {
    if (workday == null) {
        val shouldAsk = prefs.morningQuestion && prefs.isWorkingDay(today)
        return if (shouldAsk) listOf(AlertMoment(today.atTime(prefs.morningTime), AlertType.MORNING)) else emptyList()
    }
    if (workday.arrivedOnVacation) {
        return listOf(AlertMoment(workday.snoozedUntil ?: workday.date.atTime(workday.arrival), AlertType.ARRIVAL))
    }
    if (!workday.isOpen) return emptyList()
    val clockOut = AlertMoment(workday.alertTime!!, AlertType.CLOCK_OUT)
    // After a snooze the other alerts are not needed: the user has just picked the time.
    if (workday.clockOutSnoozed) return listOf(clockOut)

    val end = workday.expectedEnd!!
    return buildList {
        if (workday.needsConfirmation) {
            add(AlertMoment(workday.snoozedUntil ?: workday.date.atTime(workday.clockIn), AlertType.ARRIVAL))
        }
        if (prefs.headsUp) add(AlertMoment(end.minusMinutes(prefs.leadMinutes.toLong()), AlertType.HEADS_UP))
        workday.awaySince?.let {
            val away = workday.date.atTime(it)
            add(AlertMoment(if (workday.leftInLastHour) away else away.plusMinutes(RETURN_MINUTES), AlertType.AWAY))
        }
        add(clockOut)
    }
}

/** The alert to show right now, if any: the most recent of those already due. */
fun currentAlert(workday: Workday?, now: LocalDateTime, prefs: AppSettings): AlertType? {
    if (workday?.alertOngoing(now) == true) return AlertType.CLOCK_OUT
    return alertMoments(workday, now.toLocalDate(), prefs)
        .filter { !it.moment.isAfter(now) }
        .maxByOrNull { it.moment }?.type
}

/**
 * The next alarm: one of today's alerts, or midnight, which closes the day and opens the next one.
 * It depends only on saved data and time, so after a reboot it comes out the same.
 */
fun nextAlarm(workday: Workday?, now: LocalDateTime, prefs: AppSettings): LocalDateTime {
    val today = now.toLocalDate()
    val midnight = today.plusDays(1).atStartOfDay()
    val next = if (workday?.alertOngoing(now) == true) {
        val repeats = Duration.between(workday.alertTime, now).toMinutes() / REPEAT_MINUTES + 1
        workday.alertTime!!.plusMinutes(repeats * REPEAT_MINUTES)
    } else {
        alertMoments(workday, today, prefs).map { it.moment }.filter { it.isAfter(now) }.minOrNull()
    }
    return minOf(next ?: midnight, midnight)
}
