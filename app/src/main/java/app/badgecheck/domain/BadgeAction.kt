package app.badgecheck.domain

import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

enum class BadgeAction(/** How many minutes the alert is put off, only for the actions that snooze. */ val snoozeMinutes: Long? = null) {
    CLOCK_IN,
    REMOTE,
    CLOCK_OUT,
    UNDO_CLOCK_OUT,
    ABSENT,

    /** The time of arrival at the office counts as clock-in: picked when confirming late, or right after. */
    USE_ARRIVAL,

    /** Clock-out at the time the perimeter was left. */
    CLOCK_OUT_AT_EXIT,
    SNOOZE_15(15),
    SNOOZE_30(30),
    SNOOZE_60(60),
}

/**
 * Applies [action] to the [current] day (null if not started yet). [duration] only matters for a day
 * that opens now.
 *
 * Returns null if the action makes no sense in this state: it happens with a double tap, or with a
 * widget that was out of date. Nothing must be written in that case.
 */
fun applyAction(
    action: BadgeAction,
    current: Workday?,
    now: LocalDateTime,
    duration: Int = DEFAULT_DURATION,
    leave: Int = 0,
    workingDay: Boolean = true,
): Workday? {
    val minute = now.truncatedTo(ChronoUnit.MINUTES)
    return when (action) {
        BadgeAction.CLOCK_IN -> openDay(current, minute, WorkMode.OFFICE, duration, leave, workingDay)
        BadgeAction.REMOTE -> openDay(current, minute, WorkMode.REMOTE, duration, leave, workingDay)

        BadgeAction.CLOCK_OUT -> current?.close(current.officeExit ?: minute.toLocalTime(), Origin.CONFIRMED)

        BadgeAction.CLOCK_OUT_AT_EXIT -> current?.awaySince?.let { current.close(it, Origin.CONFIRMED) }

        BadgeAction.ABSENT -> if (current == null) {
            Workday(minute.toLocalDate(), WorkMode.ABSENT, expectedMinutes = duration, leave = leave, workingDay = workingDay)
        } else {
            null
        }

        BadgeAction.USE_ARRIVAL -> current?.takeIf { it.confirmedLate || (it.needsConfirmation && it.arrival != null) }?.let {
            val origin = if (it.needsConfirmation) Origin.CONFIRMED else Origin.CORRECTED
            it.copy(clockIn = it.arrival, clockInOrigin = origin, snoozedUntil = null)
        }

        BadgeAction.UNDO_CLOCK_OUT -> current?.takeIf { it.clockOut != null }
            // Whoever undoes it is still at work: the time they left the office no longer counts.
            ?.copy(clockOut = null, clockOutOrigin = null, awaySince = null)

        BadgeAction.SNOOZE_15, BadgeAction.SNOOZE_30, BadgeAction.SNOOZE_60 ->
            current?.takeIf { it.alertOngoing(now) || it.needsConfirmation || it.arrivedOnVacation }
                ?.copy(snoozedUntil = minute.plusMinutes(action.snoozeMinutes!!))
    }
}

private fun openDay(
    current: Workday?,
    minute: LocalDateTime,
    mode: WorkMode,
    duration: Int,
    leave: Int,
    workingDay: Boolean,
): Workday? {
    val confirming = current?.needsConfirmation == true && mode == WorkMode.OFFICE
    if (current?.clockIn != null && !confirming) return null
    return (current ?: Workday(minute.toLocalDate(), mode)).copy(
        mode = mode,
        clockIn = minute.toLocalTime(),
        clockInOrigin = Origin.CONFIRMED,
        // The arrival had already set it, leave included.
        expectedMinutes = if (confirming) current.expectedMinutes else duration,
        leave = if (confirming) current.leave else leave,
        workingDay = workingDay,
        snoozedUntil = null,
        // Whoever works on a vacation day is not absent: the reason no longer applies.
        note = current?.note.takeUnless { current?.mode == WorkMode.ABSENT },
    )
}

/** Avoids a negative duration if the clock went backwards. */
private fun Workday.close(time: LocalTime, origin: Origin): Workday? =
    takeIf { isOpen }?.copy(clockOut = maxOf(time, clockIn!!), clockOutOrigin = origin, snoozedUntil = null)

/**
 * The time the office was left, if it is believable as a clock-out: whoever taps Clock out later, from
 * home, badged back then. Before the last hour it may be a lunch whose return went undetected, and the
 * tap is what counts.
 */
val Workday.officeExit: LocalTime?
    get() = awaySince?.takeIf { mode == WorkMode.OFFICE && leftInLastHour }

/** The saved clock-out is well before the tap: it has to be said, so it can be corrected. */
fun Workday.clockOutBackdated(now: LocalDateTime): Boolean =
    clockOut != null && clockOut == officeExit &&
        Duration.between(date.atTime(clockOut), now).toMinutes() > LATE_MINUTES

/** Beyond this delay the time of the tap is probably not when the badge was used. */
private const val LATE_MINUTES = 15L

val Workday.confirmedLate: Boolean
    get() = isOpen && arrival != null && clockInOrigin == Origin.CONFIRMED &&
        Duration.between(arrival, clockIn).toMinutes() > LATE_MINUTES

/** The arrival still to confirm, once so much time has passed that the tap would save a different clock-in. */
fun Workday.arrivalToConfirm(now: LocalDateTime): LocalTime? =
    arrival?.takeIf { needsConfirmation && Duration.between(date.atTime(it), now).toMinutes() > LATE_MINUTES }

/**
 * Closes a day that was never confirmed: uses the time the perimeter was left or, failing that, the
 * expected clock-out, without going past midnight.
 */
fun estimatedClosing(workday: Workday): Workday {
    val endOfDay = workday.date.atTime(LocalTime.of(23, 59))
    val time = workday.awaySince ?: minOf(workday.expectedEnd!!, endOfDay).toLocalTime()
    return workday.close(time, Origin.ESTIMATED)!!
}
