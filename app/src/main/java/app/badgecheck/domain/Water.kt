package app.badgecheck.domain

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/** How many parts a nugget is split into: every goal in [WATER_GOALS] divides it, so nothing is lost to rounding. */
const val NUGGET_PARTS = 24
val WATER_GOALS = listOf(4, 6, 8)

/** How long the mascot waits next to the cooler before going back on its own. */
const val WAIT_MINUTES = 20L
const val WATER_LATER_MINUTES = 30L

/** A glass of water. The [goal] of that moment stays with it: changing it later must not change what was earned. */
@Entity(tableName = "bicchieri")
data class Glass(
    @ColumnInfo("quando") val moment: LocalDateTime,
    @ColumnInfo("obiettivo") val goal: Int,
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
) {
    val date: LocalDate get() = moment.toLocalDate()
}

/** Past the goal only the total makes sense. */
fun glassCount(glasses: Int, goal: Int): String = if (glasses > goal) "$glasses" else "$glasses di $goal"

/** The last time the mascot [asked] to drink, and until when it was told to wait. */
data class WaterReminder(val asked: LocalDateTime? = null, val snoozedUntil: LocalDateTime? = null)

/** What the glasses are worth: each one its share of a nugget, up to a whole one per day. */
fun waterParts(glasses: List<Glass>): Int =
    glasses.groupBy { it.date }.values.sumOf { day -> day.sumOf { NUGGET_PARTS / it.goal }.coerceAtMost(NUGGET_PARTS) }

/** A holiday, a day off or an absence, unless one is at work anyway: the reminder follows the working days. */
fun AppSettings.isFree(workday: Workday?, date: LocalDate): Boolean =
    workday?.clockIn == null && (workday?.mode == WorkMode.ABSENT || !isWorkingDay(date))

/** The glasses of the goal spread evenly between the two times. */
val AppSettings.waterInterval: Duration get() = Duration.between(waterStart, waterEnd).dividedBy(waterGoal.toLong())

/**
 * When to ask next, null if it is turned off; in the past if it is due. It starts over from the last glass, or from the
 * last time it asked: whoever ignores it is not chased. Whoever is ahead waits longer: the glasses left are spread over
 * the rest of the day. [glasses] are those of today. On a [free] day it keeps quiet.
 */
fun nextDrink(glasses: List<Glass>, reminder: WaterReminder, now: LocalDateTime, prefs: AppSettings, free: Boolean = false): LocalDateTime? {
    if (!prefs.water) return null
    val today = now.toLocalDate()
    val start = today.atTime(prefs.waterStart)
    val tomorrow = start.plusDays(1)
    val end = today.atTime(prefs.waterEnd)
    // In the evening it is over, even with a glass still due: it is too late to ask.
    if (free || glasses.size >= prefs.waterGoal || now >= end) return tomorrow
    val last = (glasses.map { it.moment } + listOfNotNull(reminder.asked)).filter { it.toLocalDate() == today }.maxOrNull()
    // Drinking or being asked again makes an older snooze pointless.
    val snoozed = reminder.snoozedUntil?.takeIf { it.toLocalDate() == today && (last == null || it > last) && glasses.none { glass -> glass.moment > it.minusMinutes(WATER_LATER_MINUTES) } }
    val next = maxOf(snoozed ?: last?.plus(prefs.pause(last, prefs.waterGoal - glasses.size)) ?: start, start)
    return if (next < end) next else tomorrow
}

/** From [last], with so many glasses [left]. Never shorter than usual: whoever is behind does not have to catch up. */
private fun AppSettings.pause(last: LocalDateTime, left: Int): Duration =
    maxOf(waterInterval, Duration.between(last, last.toLocalDate().atTime(waterEnd)).dividedBy(left + 1L))

/** Levels of the cooler in tools/mascot.py, from full to almost empty. */
const val COOLER_LEVELS = 12

/** The water goes down with every glass, and the last is that of the goal. */
fun coolerLevel(glasses: Int, goal: Int): Int = minOf((glasses * (COOLER_LEVELS - 1) + goal - 1) / goal, COOLER_LEVELS - 1)

/** The next glass, as shown on screen. */
sealed interface NextGlass {
    data object Now : NextGlass
    data class At(val moment: LocalDateTime) : NextGlass
    /** The day is over, the goal is not reached. */
    data object Tomorrow : NextGlass
    data object Done : NextGlass
    /** Not a day of work: nobody asks, and a glass counts all the same. */
    data object Free : NextGlass
}

/** It is worth knowing with the reminder turned off too. [glasses] are those of today. */
fun nextGlass(glasses: List<Glass>, reminder: WaterReminder, now: LocalDateTime, prefs: AppSettings, free: Boolean = false): NextGlass {
    if (glasses.size >= prefs.waterGoal) return NextGlass.Done
    if (free) return NextGlass.Free
    val next = nextDrink(glasses, reminder, now, prefs.copy(water = true))
    return when {
        next == null || next <= now || prefs.water && reminder.isWaiting(glasses, now) -> NextGlass.Now
        next.toLocalDate() > now.toLocalDate() -> NextGlass.Tomorrow
        else -> NextGlass.At(next)
    }
}

/** Whether the mascot is still next to the cooler: it asked a moment ago, and nobody has answered. */
fun WaterReminder.isWaiting(glasses: List<Glass>, now: LocalDateTime): Boolean {
    val since = asked ?: return false
    return now >= since && now < since.plusMinutes(WAIT_MINUTES) && glasses.none { it.moment >= since } && (snoozedUntil == null || snoozedUntil < since)
}
