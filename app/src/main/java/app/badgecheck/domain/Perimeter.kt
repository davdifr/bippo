package app.badgecheck.domain

import java.time.Duration
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** Time to stay inside before an arrival is taken as real. */
const val DWELL_MINUTES = 2L

/** Whoever leaves this soon without confirming was just passing by. */
private const val PASS_BY_MINUTES = 15L

/** Before this time, whoever is at the office is finishing the previous day, not starting a new one. */
private const val FIRST_HOUR = 5

enum class Perimeter { ENTERED, DWELLED, EXITED }

/**
 * The day after a perimeter event. Null means no day: if there was one, it was a false arrival and has
 * to go. [arrival] is the time the perimeter was entered, [isWorkingDay] tells whether an arrival
 * counts today.
 */
fun applyPerimeter(
    event: Perimeter,
    workday: Workday?,
    now: LocalDateTime,
    arrival: LocalDateTime,
    isWorkingDay: Boolean,
    duration: Int,
    leave: Int = 0,
): Workday? {
    val minute = now.truncatedTo(ChronoUnit.MINUTES)
    return when (event) {
        Perimeter.ENTERED -> workday?.copy(awaySince = null)

        Perimeter.DWELLED -> if (now.hour < FIRST_HOUR) {
            workday?.copy(awaySince = null)
        } else if (workday?.mode == WorkMode.ABSENT) {
            // Only vacation from the calendar can be overridden: "Absent" was the user's own choice.
            if (absenceType(workday.note) == null || workday.arrival != null) {
                workday
            } else {
                workday.copy(arrival = arrival.truncatedTo(ChronoUnit.MINUTES).toLocalTime())
            }
        } else if (workday == null && isWorkingDay) {
            val time = arrival.truncatedTo(ChronoUnit.MINUTES).toLocalTime()
            Workday(
                date = now.toLocalDate(),
                mode = WorkMode.OFFICE,
                clockIn = time,
                clockInOrigin = Origin.ESTIMATED,
                expectedMinutes = duration,
                arrival = time,
                leave = leave,
            )
        } else {
            workday?.copy(awaySince = null)
        }

        Perimeter.EXITED -> when {
            workday?.arrivedOnVacation == true -> workday.copy(arrival = null, snoozedUntil = null)
            workday?.isOpen != true || workday.mode != WorkMode.OFFICE -> workday
            workday.needsConfirmation && Duration.between(
                workday.date.atTime(workday.clockIn), now,
            ).toMinutes() < PASS_BY_MINUTES -> null
            // Whoever leaves does not wait for the snooze: the alert is needed now.
            else -> workday.copy(
                awaySince = workday.awaySince ?: minute.toLocalTime(),
                snoozedUntil = workday.snoozedUntil.takeUnless { workday.clockOutSnoozed },
            )
        }
    }
}
