package app.badgecheck.domain

import java.time.LocalDate
import java.time.Month

/** The days the scene dresses up for: nothing to do with work, they come round whether one is at the office or not. */
enum class Festivity { CHRISTMAS, NEW_YEAR, EASTER }

/** Christmas lasts from its eve to Saint Stephen's, the new year from the last night of the old one, Easter until its Monday. */
fun festivity(date: LocalDate): Festivity? = when {
    date.month == Month.DECEMBER && date.dayOfMonth in 24..26 -> Festivity.CHRISTMAS
    date.month == Month.DECEMBER && date.dayOfMonth == 31 || date.dayOfYear == 1 -> Festivity.NEW_YEAR
    date == easter(date.year) || date == easter(date.year).plusDays(1) -> Festivity.EASTER
    else -> null
}
