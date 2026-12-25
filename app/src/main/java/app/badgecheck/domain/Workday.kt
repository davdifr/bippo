package app.badgecheck.domain

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** 8 hours and 45 minutes, lunch break included. */
const val DEFAULT_DURATION = 525

/** [stored] is the value in the database, unchanged since the first version. */
enum class WorkMode(val stored: String, val label: String) {
    OFFICE("SEDE", "In sede"),
    REMOTE("SMART_WORKING", "Smart working"),
    ABSENT("ASSENTE", "Assente"),
}

/** [stored] is the value in the database, unchanged since the first version. */
enum class Origin(val stored: String) { CONFIRMED("CONFERMATA"), ESTIMATED("STIMATA"), CORRECTED("CORRETTA") }

/**
 * A day, that is one row of the history. Total and balance are computed, not saved.
 *
 * Table and columns keep the names they had in the first version, in Italian, so the history already
 * on phones and in backups stays readable.
 */
@Entity(tableName = "giornate")
data class Workday(
    @PrimaryKey @ColumnInfo(name = "data") val date: LocalDate,
    @ColumnInfo(name = "modalita") val mode: WorkMode,
    @ColumnInfo(name = "entrata") val clockIn: LocalTime? = null,
    @ColumnInfo(name = "uscita") val clockOut: LocalTime? = null,
    @ColumnInfo(name = "origine_entrata") val clockInOrigin: Origin? = null,
    @ColumnInfo(name = "origine_uscita") val clockOutOrigin: Origin? = null,
    /** Minutes expected that day: saved here so that changing them later does not alter the past. */
    @ColumnInfo(name = "durata_prevista") val expectedMinutes: Int = DEFAULT_DURATION,
    @ColumnInfo(name = "nota") val note: String? = null,
    /** Next alert, clock-in or clock-out, if it was snoozed. */
    @ColumnInfo(name = "rimandata_a") val snoozedUntil: LocalDateTime? = null,
    /** Time the office perimeter was entered. */
    @ColumnInfo(name = "arrivo") val arrival: LocalTime? = null,
    /** Since when we have been outside the perimeter, while the day is open. */
    @ColumnInfo(name = "fuori_dalle") val awaySince: LocalTime? = null,
    /** Whether it was a working day: saved here so that changing the days does not alter the past. */
    @ColumnInfo(name = "lavorativa", defaultValue = "1") val workingDay: Boolean = true,
    /** Minutes of leave already taken off [expectedMinutes]. Null in rows from before 0.9. */
    @ColumnInfo(name = "permesso") val leave: Int? = 0,
) {
    /** With the date, because clocking in late can push it past midnight. */
    val expectedEnd: LocalDateTime?
        get() = clockIn?.let { date.atTime(it).plusMinutes(expectedMinutes.toLong()) }

    val isOpen: Boolean get() = clockIn != null && clockOut == null

    /** The clock-in comes from the geofence and nobody has confirmed it yet. */
    val needsConfirmation: Boolean get() = isOpen && clockInOrigin == Origin.ESTIMATED

    /** At the office although the calendar says vacation: the day stays absent until confirmed. */
    val arrivedOnVacation: Boolean
        get() = mode == WorkMode.ABSENT && arrival != null && absenceType(note) != null

    /** Marked by hand as a day without work, a long weekend or the office closed: an absence that nobody has to justify. */
    val isDayOff: Boolean get() = mode == WorkMode.ABSENT && note?.trim().equals(DAY_OFF, ignoreCase = true)

    /** Minutes worked, null while the day is open. */
    val total: Int?
        get() = if (clockIn != null && clockOut != null) {
            Duration.between(clockIn, clockOut).toMinutes().toInt()
        } else {
            null
        }

    /** Also null on non-working days: without expected hours there is no difference to count. */
    val balance: Int? get() = total?.minus(expectedMinutes)?.takeIf { workingDay }
}

/** How much of the time between clock-in and expected clock-out has passed, from 0 to 1. */
fun Workday.progress(time: LocalDateTime): Float? {
    val start = date.atTime(clockIn ?: return null)
    val total = Duration.between(start, expectedEnd ?: return null).toMinutes()
    if (total <= 0) return 1f
    return (Duration.between(start, time).toMinutes().toFloat() / total).coerceIn(0f, 1f)
}
