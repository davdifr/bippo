package app.badgecheck.domain

import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportTest {
    private val monday = LocalDate.of(2026, 12, 21)
    private val closed = Workday(monday, WorkMode.OFFICE, LocalTime.of(8, 30), LocalTime.of(17, 20), Origin.CONFIRMED, Origin.CONFIRMED)

    private fun rows(vararg workdays: Workday) = csv(workdays.toList()).removePrefix("\uFEFF").split("\r\n").dropLast(1)

    @Test
    fun `one row a day, oldest first, under the titles`() {
        val home = Workday(monday.plusDays(1), WorkMode.REMOTE, LocalTime.of(9, 0), LocalTime.of(17, 0), Origin.ESTIMATED, Origin.CONFIRMED, note = "Da casa")
        assertEquals(
            listOf(
                "Data;Giorno;Modalità;Entrata;Uscita;Totale;Saldo;Stimata;Nota",
                "21/12/2026;lunedì;In sede;8:30;17:20;8:50;+0:05;;",
                "22/12/2026;martedì;Smart working;9:00;17:00;8:00;-0:45;sì;Da casa",
            ),
            rows(home, closed),
        )
        assertTrue(csv(emptyList()).startsWith("\uFEFFData;"))
        assertEquals("bippo-2026-12.csv", csvName(YearMonth.of(2026, 12)))
    }

    @Test
    fun `absences and days still open have no hours`() {
        assertEquals(
            listOf("21/12/2026;lunedì;Assente;;;;;;Ferie", "22/12/2026;martedì;Giorno libero;;;;;;", "23/12/2026;mercoledì;In sede;8:30;;;;;"),
            rows(
                Workday(monday, WorkMode.ABSENT, note = "Ferie"),
                Workday(monday.plusDays(1), WorkMode.ABSENT, note = "Giorno libero"),
                closed.copy(date = monday.plusDays(2), clockOut = null, clockOutOrigin = null),
            ).drop(1),
        )
    }

    @Test
    fun `a note cannot break the table, or pass for a formula`() {
        assertEquals("\"Riunione; \"\"kick-off\"\"\"", rows(closed.copy(note = "Riunione; \"kick-off\""))[1].substringAfter(";;"))
        assertEquals("'=1+1", rows(closed.copy(note = "=1+1"))[1].substringAfter(";;"))
    }
}
