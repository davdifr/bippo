package app.badgecheck.domain

import java.time.LocalDate
import java.time.LocalTime

/** The Monday of the same week. */
val LocalDate.monday: LocalDate get() = minusDays(dayOfWeek.value - 1L)

/** Name of the Italian public holiday, or null on an ordinary day. */
fun publicHoliday(date: LocalDate): String? {
    val easter = easter(date.year)
    return when (date) {
        easter -> "Pasqua"
        easter.plusDays(1) -> "Lunedì dell’Angelo"
        else -> FIXED_HOLIDAYS[date.monthValue to date.dayOfMonth]
            // Public holiday since 2026.
            ?: "San Francesco".takeIf { date.year >= 2026 && date.monthValue == 10 && date.dayOfMonth == 4 }
    }
}

private val FIXED_HOLIDAYS = mapOf(
    (1 to 1) to "Capodanno",
    (1 to 6) to "Epifania",
    (4 to 25) to "Festa della Liberazione",
    (5 to 1) to "Festa del Lavoro",
    (6 to 2) to "Festa della Repubblica",
    (8 to 15) to "Ferragosto",
    (11 to 1) to "Ognissanti",
    (12 to 8) to "Immacolata",
    (12 to 25) to "Natale",
    (12 to 26) to "Santo Stefano",
)

/** The holiday of one's own town: the only one on the calendar that the app cannot know by itself. */
const val PATRON_DAY = "Santo patrono"

/** A day when nobody is expected to work, without being a holiday. */
const val DAY_OFF = "Giorno libero"

/** The same holiday in the few letters the widget has room for. */
fun shortHoliday(name: String): String = when (name) {
    "Lunedì dell’Angelo" -> "Pasquetta"
    "Festa della Liberazione" -> "25 aprile"
    "Festa del Lavoro" -> "1º maggio"
    "Festa della Repubblica" -> "2 giugno"
    PATRON_DAY -> "Patrono"
    else -> name
}

/** Meeus's Gregorian algorithm. */
internal fun easter(year: Int): LocalDate {
    val a = year % 19
    val b = year / 100
    val c = year % 100
    val h = (19 * a + b - b / 4 - (b - (b + 8) / 25 + 1) / 3 + 15) % 30
    val l = (32 + 2 * (b % 4) + 2 * (c / 4) - h - c % 4) % 7
    val m = (a + 11 * h + 22 * l) / 451
    val n = h + l - 7 * m + 114
    return LocalDate.of(year, n / 31, n % 31 + 1)
}

/**
 * A calendar event on a given day. [minutes] is null if it lasts all day; [start] is in minutes from
 * midnight.
 */
data class CalendarEvent(val title: String, val minutes: Int?, val start: Int = 0)

/** Absence taken from the calendar: the whole day, or only [minutes] of leave. */
data class Absence(val reason: String, val minutes: Int?)

// Whole words: "Partita" is not a PAR (paid leave).
private val VACATION = Regex("""\bferie\b""", RegexOption.IGNORE_CASE)
private val PAR = Regex("""\bPAR\b""")

private val CalendarEvent.isLeave: Boolean get() = VACATION.containsMatchIn(title) || PAR.containsMatchIn(title)

/** Leave as long as the day, or several that cover it, counts as a full absence. */
fun absence(events: List<CalendarEvent>, duration: Int): Absence? {
    val valid = events.filter { it.isLeave }
    if (valid.isEmpty()) return null
    valid.find { it.minutes == null }?.let { return Absence(it.title, null) }
    val minutes = valid.sumOf { it.minutes!! }
    return Absence(valid.first().title, minutes.takeIf { it < duration })
}

/** After some leave, how long to wait for an arrival before asking about working from home. */
private const val WAIT_AFTER_LEAVE = 30

/** When to ask the morning question: if on leave at that time, after it ends. */
fun questionTime(events: List<CalendarEvent>, prefs: AppSettings): LocalTime {
    val planned = prefs.morningTime.toSecondOfDay() / 60
    var time = planned
    events.filter { it.isLeave && it.minutes != null }.sortedBy { it.start }.forEach {
        val end = it.start + it.minutes!!
        if (time in it.start until end) time = end
    }
    if (time == planned) return prefs.morningTime
    return LocalTime.ofSecondOfDay(minOf(time + WAIT_AFTER_LEAVE, 24 * 60 - 1) * 60L)
}

data class PhoneCalendar(val id: Long, val name: String, val account: String) {
    val key: String get() = "$account\n$name"
}

/**
 * The selected calendar among those on the phone. After a restore elsewhere the same id may point to
 * another one: the key decides. Null if it is missing, for example because it has not synced yet.
 */
fun selectedCalendar(prefs: AppSettings, calendars: List<PhoneCalendar>): PhoneCalendar? {
    val sameId = calendars.find { it.id == prefs.calendar }
    val key = prefs.calendarKey ?: return sameId
    return sameId?.takeIf { it.key == key } ?: calendars.find { it.key == key }
}

/** The absences in a period. Weekends and holidays are left out: there is nothing to account for. */
fun absences(events: Map<LocalDate, List<CalendarEvent>>, prefs: AppSettings): Map<LocalDate, Absence> =
    events.filterKeys(prefs::isWorkingDay)
        .mapNotNull { (date, dayEvents) -> absence(dayEvents, prefs.durationOn(date))?.let { date to it } }
        .toMap()

/** The title can be long: in a calendar cell the type is enough. */
fun absenceType(reason: String?): String? = when {
    reason == null -> null
    VACATION.containsMatchIn(reason) -> "Ferie"
    PAR.containsMatchIn(reason) -> "PAR"
    else -> null
}
