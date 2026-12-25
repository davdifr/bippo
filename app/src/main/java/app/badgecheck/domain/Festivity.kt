package app.badgecheck.domain

import java.time.LocalDate
import java.time.Month

/** The days the sky of the scene joins in: nothing to do with work, they come round whether one is at the office or not. */
enum class Festivity { CHRISTMAS, NEW_YEAR }

/** Christmas lasts from its eve to Saint Stephen's, the new year from the last night of the old one. */
fun festivity(date: LocalDate): Festivity? = when {
    date.month == Month.DECEMBER && date.dayOfMonth in 24..26 -> Festivity.CHRISTMAS
    date.month == Month.DECEMBER && date.dayOfMonth == 31 || date.dayOfYear == 1 -> Festivity.NEW_YEAR
    else -> null
}
