package app.badgecheck.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.tan

/** What the widget's mascot is doing. [leisure] is free time, with its pastimes: guitar and bubbles only once bought, see [Pastime]. */
enum class Mood(val leisure: Boolean = false) {
    GREETING, WORK, LUNCH, PARTY, BALL(true), COFFEE(true), BOOK(true), GAME(true), DRAWING(true), HEADPHONES(true), GUITAR(true), BUBBLES(true), NIGHT
}

private val WAKE_UP = LocalTime.of(5, 0)
private val AFTERNOON = LocalTime.of(14, 0)
private val EVENING = LocalTime.of(22, 0)

/** How often the pastime changes in free time. */
private const val SLOT_MINUTES = 45L
private val SLOTS = generateSequence(WAKE_UP) { it.plusMinutes(SLOT_MINUTES) }.takeWhile { it < EVENING }.toList()

/** How long the clock-out is celebrated: the confetti fall, a few more hops and it is over. */
const val PARTY_SECONDS = 10L

/** Work wins while working, even at night, except at lunch when it is not time to clock out yet; right after clocking out there is a [party]; then the time decides. */
fun mood(workday: Workday?, now: LocalDateTime, prefs: AppSettings, party: Boolean = false): Mood {
    val time = now.toLocalTime()
    return when {
        workday?.isOpen == true -> if (prefs.isLunchtime(time) && !workday.alertOngoing(now)) Mood.LUNCH else Mood.WORK
        party && workday?.clockOut != null -> Mood.PARTY
        time < WAKE_UP || time >= EVENING -> Mood.NIGHT
        workday == null && prefs.isWorkingDay(now.toLocalDate()) && time < AFTERNOON -> Mood.GREETING
        else -> pastime(now, prefs)
    }
}

/** In rotation: each slot takes the next pastime, and each day starts from a different one. No ball in the dark, and nothing that is not there to play with. */
private fun pastime(now: LocalDateTime, prefs: AppSettings): Mood {
    val today = now.toLocalDate()
    val pastimes = Mood.entries.filter { it.leisure && it !in prefs.missing }
    fun after(selected: Mood) = pastimes[(pastimes.indexOf(selected) + 1) % pastimes.size]
    fun allowed(selected: Mood, moment: LocalDateTime) = if (selected == Mood.BALL && isDark(moment)) after(selected) else selected
    val slots = SLOTS.map(today::atTime).filter { it <= now }
    val first = allowed(pastimes[Math.floorMod(today.toEpochDay(), pastimes.size.toLong()).toInt()], slots.first())
    val last = slots.drop(1).fold(first) { before, slot -> allowed(after(before), slot) }
    // If darkness falls halfway through a slot it switches to the headphones: coffee is already the next slot.
    return if (last == Mood.BALL && isDark(now)) Mood.HEADPHONES else last
}

/** What is outside. At dawn it goes the other way round, from dusk to the low sun of the sunset. */
enum class Sky {
    DAY, SUNSET, DUSK, NIGHT;

    val isDark: Boolean get() = this == DUSK || this == NIGHT
}

/** How long the low sun lasts, and how long the light once it is gone. */
private const val TWILIGHT_MINUTES = 20L

fun sky(now: LocalDateTime): Sky {
    val (sunrise, sunset) = sun(now.toLocalDate())
    return when {
        now < sunrise.minusMinutes(TWILIGHT_MINUTES) || now >= sunset.plusMinutes(TWILIGHT_MINUTES) -> Sky.NIGHT
        now < sunrise || now >= sunset -> Sky.DUSK
        now < sunrise.plusMinutes(TWILIGHT_MINUTES) || now >= sunset.minusMinutes(TWILIGHT_MINUTES) -> Sky.SUNSET
        else -> Sky.DAY
    }
}

fun isDark(now: LocalDateTime): Boolean = sky(now).isDark

private val ROME = ZoneId.of("Europe/Rome")
private const val LATITUDE = 42.0
private const val LONGITUDE = 12.5

/** Sunrise and sunset in central Italy: date and formula are enough, with no location or network. Elsewhere in Italy it is slightly off. */
internal fun sun(date: LocalDate): Pair<LocalDateTime, LocalDateTime> {
    val angle = 2 * PI * (date.dayOfYear - 81) / 365
    val offset = 9.87 * sin(2 * angle) - 7.53 * cos(angle) - 1.5 * sin(angle)
    val declination = Math.toRadians(-23.44) * cos(2 * PI * (date.dayOfYear + 10) / 365)
    val latitude = Math.toRadians(LATITUDE)
    val halfDaylight = 4 * Math.toDegrees(
        acos(sin(Math.toRadians(-0.833)) / (cos(latitude) * cos(declination)) - tan(latitude) * tan(declination)),
    )
    val utcOffset = ROME.rules.getOffset(date.atTime(12, 0)).totalSeconds / 60
    val solarNoon = 720 - 4 * LONGITUDE - offset + utcOffset
    fun at(minutes: Double) = date.atStartOfDay().plusMinutes(minutes.roundToLong())
    return at(solarNoon - halfDaylight) to at(solarNoon + halfDaylight)
}

/** When the mood, or the sky, may change without anyone touching anything. Slots only matter in free time. */
fun nextMoodChange(now: LocalDateTime, current: Mood, prefs: AppSettings): LocalDateTime {
    if (current == Mood.PARTY) return now.plusSeconds(PARTY_SECONDS)
    val today = now.toLocalDate()
    val skyChanges = sun(today).toList().flatMap { listOf(it.minusMinutes(TWILIGHT_MINUTES), it, it.plusMinutes(TWILIGHT_MINUTES)) }
    val slots = when {
        current.leisure -> SLOTS
        prefs.lunch -> listOf(WAKE_UP, AFTERNOON, prefs.lunchStart, prefs.lunchEnd)
        else -> listOf(WAKE_UP, AFTERNOON)
    }
    return ((slots + EVENING).map(today::atTime) + skyChanges).filter { it.isAfter(now) }.minOrNull()
        ?: today.plusDays(1).atTime(WAKE_UP)
}
