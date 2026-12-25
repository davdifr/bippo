package app.badgecheck.domain

import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val CSV_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy")
private val HEADER = listOf("Data", "Giorno", "Modalità", "Entrata", "Uscita", "Totale", "Saldo", "Stimata", "Nota")

/** Like "bippo-2026-12.csv". */
fun csvName(month: YearMonth): String = "bippo-$month.csv"

/**
 * The days as a table, one row each, oldest first. Written for a spreadsheet set to Italian: semicolons between the
 * fields, because there the comma is the decimal mark, and dates as day, month, year.
 */
fun csv(workdays: List<Workday>): String {
    val rows = workdays.sortedBy { it.date }.map { day ->
        listOf(
            day.date.format(CSV_DATE),
            day.date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ITALIAN),
            if (day.isDayOff) DAY_OFF else day.mode.label,
            day.clockIn?.text().orEmpty(),
            day.clockOut?.text().orEmpty(),
            day.total?.let(::duration).orEmpty(),
            day.balance?.let(::balance).orEmpty(),
            if (day.isEstimated) "sì" else "",
            // The reason of a day off is already in its own column.
            day.note?.takeUnless { day.isDayOff }?.let(::plain).orEmpty(),
        )
    }
    // The mark at the start tells a spreadsheet that the accents are UTF-8.
    return "\uFEFF" + (listOf(HEADER) + rows).joinToString("") { row -> row.joinToString(";", postfix = "\r\n", transform = ::field) }
}

/** A note is the only free text: one that starts like a formula is kept from being run as one. */
private fun plain(note: String): String = if (note.isNotEmpty() && note[0] in "=+-@\t\r") "'$note" else note

private fun field(text: String): String =
    if (text.any { it in ";\"\r\n" }) "\"" + text.replace("\"", "\"\"") + "\"" else text
