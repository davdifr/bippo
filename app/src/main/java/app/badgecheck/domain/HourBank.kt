package app.badgecheck.domain

import java.time.LocalDate

/** [toReview]: days with an estimated time, which leave the total uncertain until corrected. */
data class HourBank(val minutes: Int, val toReview: List<LocalDate>) {
    val text: String get() = (if (toReview.isEmpty()) "" else "circa ") + balance(minutes)
}

/**
 * The extra hours built up, negative if they are owed. Always worked out from the history: it changes
 * on its own when a day is closed or corrected.
 */
fun hourBank(workdays: List<Workday>) = HourBank(
    minutes = workdays.sumOf { it.balance ?: 0 },
    toReview = workdays.filter { it.balance != null && it.isEstimated }.map { it.date }.sorted(),
)

/** Leave is measured against that day's own duration: changing the settings later does not alter the past. */
fun Workday.withLeave(events: List<CalendarEvent>): Workday =
    withLeave(absence(events, expectedMinutes + (leave ?: 0))?.minutes ?: 0)

/** Brings the expected duration in line with the [minutes] of leave now in the calendar. */
fun Workday.withLeave(minutes: Int): Workday =
    if (clockIn == null || leave == null || leave == minutes) {
        this
    } else {
        copy(expectedMinutes = expectedMinutes + leave - minutes, leave = minutes)
    }
