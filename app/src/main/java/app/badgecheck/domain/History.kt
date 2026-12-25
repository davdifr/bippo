package app.badgecheck.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** The times picked by hand for a day, before saving them. */
data class DayEdit(
    val mode: WorkMode,
    val clockIn: LocalTime?,
    val clockOut: LocalTime?,
    val note: String,
)

fun editOf(workday: Workday?) = DayEdit(
    mode = workday?.mode ?: WorkMode.OFFICE,
    clockIn = workday?.clockIn,
    clockOut = workday?.clockOut,
    note = workday?.note.orEmpty(),
)

/** What an absence can be put down to with one tap; anything else goes in the note. */
val ABSENCE_REASONS = listOf("Ferie", DAY_OFF)

/** What prevents saving, or null if all is well. Only today may lack the clock-out. */
fun DayEdit.error(date: LocalDate, now: LocalDateTime): String? = when {
    mode == WorkMode.ABSENT -> null
    clockIn == null -> "Indica l’ora di entrata."
    clockOut == null && date != now.toLocalDate() -> "Indica l’ora di uscita."
    clockOut != null && clockOut < clockIn -> "L’uscita non può precedere l’entrata."
    date.atTime(clockOut ?: clockIn).isAfter(now) -> "L’orario non è ancora passato."
    else -> null
}

/**
 * Applies a valid [edit] to the [current] day, null if that day was empty. Saving counts as a review:
 * even an estimated time left unchanged becomes corrected by hand.
 */
fun applyEdit(
    edit: DayEdit,
    current: Workday?,
    date: LocalDate,
    duration: Int,
    leave: Int = 0,
    workingDay: Boolean = true,
): Workday {
    val base = (current ?: Workday(date, edit.mode, expectedMinutes = duration, leave = leave, workingDay = workingDay))
        .copy(mode = edit.mode, note = edit.note.trim().ifEmpty { null }, snoozedUntil = null)
    if (edit.mode == WorkMode.ABSENT) {
        return base.copy(clockIn = null, clockOut = null, clockInOrigin = null, clockOutOrigin = null, awaySince = null, arrival = null)
    }
    return base.copy(
        clockIn = edit.clockIn,
        clockOut = edit.clockOut,
        clockInOrigin = origin(current?.clockIn, edit.clockIn, current?.clockInOrigin),
        clockOutOrigin = origin(current?.clockOut, edit.clockOut, current?.clockOutOrigin),
    )
}

private fun origin(before: LocalTime?, after: LocalTime?, current: Origin?): Origin? = when {
    after == null -> null
    before == after && current == Origin.CONFIRMED -> current
    else -> Origin.CORRECTED
}

/** A time worked out by the app and never reviewed. */
val Workday.isEstimated: Boolean
    get() = clockInOrigin == Origin.ESTIMATED || clockOutOrigin == Origin.ESTIMATED

/**
 * Working days gone by without a trace, from [firstDay] on record: before it the app was not in use. Hours of leave do
 * not explain them, a whole day off in the calendar does.
 */
fun missingDays(
    from: LocalDate,
    until: LocalDate,
    recorded: Set<LocalDate>,
    absences: Map<LocalDate, Absence>,
    firstDay: LocalDate?,
    today: LocalDate,
    prefs: AppSettings,
): Set<LocalDate> {
    if (firstDay == null) return emptySet()
    return generateSequence(maxOf(from, firstDay)) { it.plusDays(1) }
        .takeWhile { it <= until && it < today }
        .filter { day -> day !in recorded && prefs.isWorkingDay(day) && absences[day]?.let { it.minutes == null } != true }
        .toSet()
}

data class Summary(val inOffice: Int, val fromHome: Int, val absences: Int, val minutes: Int, val balance: Int)

/** Totals of the closed days; one still open counts among the days but not in the hours. */
fun summary(workdays: List<Workday>) = Summary(
    inOffice = workdays.count { it.mode == WorkMode.OFFICE },
    fromHome = workdays.count { it.mode == WorkMode.REMOTE },
    absences = workdays.count { it.mode == WorkMode.ABSENT && !it.isDayOff },
    minutes = workdays.sumOf { it.total ?: 0 },
    balance = workdays.sumOf { it.balance ?: 0 },
)
