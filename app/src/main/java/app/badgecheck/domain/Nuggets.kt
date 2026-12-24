package app.badgecheck.domain

import java.time.LocalDate

/**
 * The nuggets the mascot has dug up so far: one for each finished day. Always worked out from
 * the history, like [hourBank]: there is no counter to keep in line, or to tamper with.
 *
 * Hours do not matter, so staying longer earns no more than going home. A weekend or a holiday pays
 * only if worked. Days before the first one the app saw happen do not count: filling in the past
 * by hand would otherwise make nuggets out of nothing. From then on even a day typed in is fine, because
 * nobody can get past one per day.
 */
fun nuggets(workdays: List<Workday>, today: LocalDate): Int {
    val start = workdays.filter { it.seenHappening }.minOfOrNull { it.date } ?: return 0
    return workdays.count { it.date in start..today && it.hasNugget }
}

/** An estimated time has to be reviewed first. Absences count, unless the day was off anyway: resting must not cost anything. */
private val Workday.hasNugget: Boolean
    get() = if (mode == WorkMode.ABSENT) workingDay else total != null && !isEstimated

/** Clocked with a tap at that moment, or noticed by the geofence: not just typed in later. */
private val Workday.seenHappening: Boolean
    get() = clockInOrigin == Origin.CONFIRMED || clockOutOrigin == Origin.CONFIRMED || arrival != null

/** [today]: whether one of them was found today, for the work. [parts]: how much of the next one the water has already earned, out of [NUGGET_PARTS]. */
data class Mine(val nuggets: Int, val today: Boolean, val parts: Int = 0)

fun mine(workdays: List<Workday>, today: LocalDate, glasses: List<Glass> = emptyList()): Mine {
    val worked = nuggets(workdays, today)
    val water = waterParts(glasses)
    return Mine(worked + water / NUGGET_PARTS, today = worked > nuggets(workdays.filter { it.date != today }, today), parts = water % NUGGET_PARTS)
}
