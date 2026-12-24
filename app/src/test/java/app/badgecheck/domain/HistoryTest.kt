package app.badgecheck.domain

import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryTest {
    private val today = LocalDate.of(2026, 12, 22)
    private val yesterday = today.minusDays(1)
    private val now = today.atTime(18, 0)
    private fun time(time: String) = LocalTime.parse(time)
    private fun times(clockIn: String?, clockOut: String?, mode: WorkMode = WorkMode.OFFICE) =
        DayEdit(mode, clockIn?.let(::time), clockOut?.let(::time), "")

    @Test fun `a forgotten day is entered from scratch`() {
        val updated = applyEdit(times("08:30", "17:20"), null, yesterday, 525)
        assertEquals(530, updated.total)
        assertEquals(5, updated.balance)
        assertEquals(Origin.CORRECTED, updated.clockInOrigin)
        assertEquals(Origin.CORRECTED, updated.clockOutOrigin)
    }

    @Test fun `changing the clock-out does not touch the confirmed clock-in`() {
        val estimatedWorkday = Workday(
            yesterday, WorkMode.OFFICE, time("08:30"), time("17:15"), Origin.CONFIRMED, Origin.ESTIMATED, 480,
        )
        assertTrue(estimatedWorkday.isEstimated)
        val updated = applyEdit(times("08:30", "17:40"), estimatedWorkday, yesterday, 525)
        assertEquals(Origin.CONFIRMED, updated.clockInOrigin)
        assertEquals(Origin.CORRECTED, updated.clockOutOrigin)
        assertEquals("la durata di quel giorno resta", 480, updated.expectedMinutes)
        assertFalse(applyEdit(editOf(estimatedWorkday), estimatedWorkday, yesterday, 525).isEstimated)
    }

    @Test fun `only possible times`() {
        assertNull(times("08:30", "17:15").error(yesterday, now))
        assertNotNull(times(null, "17:15").error(yesterday, now))
        assertNotNull(times("08:30", null).error(yesterday, now))
        assertNull("oggi si può essere ancora al lavoro", times("08:30", null).error(today, now))
        assertNotNull(times("17:15", "08:30").error(yesterday, now))
        assertNotNull(times("08:30", "18:30").error(today, now))
        assertNull(times(null, null, WorkMode.ABSENT).error(yesterday, now))
    }

    @Test fun `marking an absence removes the times`() {
        val present = applyEdit(times("08:30", "17:20"), null, yesterday, 525)
        val absent = applyEdit(DayEdit(WorkMode.ABSENT, time("08:30"), time("17:20"), " Ferie "), present, yesterday, 525)
        assertNull(absent.clockIn)
        assertNull(absent.clockOut)
        assertEquals("Ferie", absent.note)
    }

    @Test fun `totals of the period`() {
        val total = summary(
            listOf(
                applyEdit(times("08:30", "17:20"), null, yesterday, 525),
                applyEdit(times("09:00", "17:00", WorkMode.REMOTE), null, yesterday, 525),
                applyEdit(times(null, null, WorkMode.ABSENT), null, yesterday, 525),
                applyEdit(times("08:30", null), null, today, 525),
            ),
        )
        assertEquals(Summary(inOffice = 2, fromHome = 1, absences = 1, minutes = 1010, balance = -40), total)
    }

    @Test
    fun `only past working days without a trace are missing`() {
        fun day(n: Int) = LocalDate.of(2026, 12, n)
        val absences = mapOf(day(10) to Absence("Ferie", null), day(11) to Absence("PAR", 120))
        fun missing(firstDay: LocalDate?) =
            missingDays(day(1), day(31), setOf(day(3), day(9)), absences, firstDay, today = day(15), prefs = AppSettings())
        // Not the 8th, a holiday, nor the weekends, nor the whole day off on the 10th.
        assertEquals(setOf(day(4), day(7), day(11), day(14)), missing(day(3)))
        assertEquals(emptySet<LocalDate>(), missing(null))
    }
}
