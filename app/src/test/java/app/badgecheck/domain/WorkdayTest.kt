package app.badgecheck.domain

import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WorkdayTest {
    private val today = LocalDate.of(2026, 12, 22)
    private val morning = today.atTime(9, 0)

    private fun Workday?.after(action: BadgeAction, time: String) =
        applyAction(action, this, today.atTime(LocalTime.parse(time)))

    private val inOffice = null.after(BadgeAction.CLOCK_IN, "08:30:42")
    private val closedWorkday = inOffice.after(BadgeAction.CLOCK_OUT, "17:20:59")

    @Test fun `office day as in the draft`() {
        val pending = DayView(
            "Entrato 8:30", "Uscita 17:15", listOf(DayButton("Uscita", BadgeAction.CLOCK_OUT)),
            highlight = Highlight("Uscita", "17:15", "Entrato 8:30", "Entrato 8:30"),
        )
        assertEquals(pending, dayView(inOffice, morning))
        assertEquals("8:30–17:20", dayView(closedWorkday, morning).title)
        assertEquals("Totale 8:50, saldo +0:05", dayView(closedWorkday, morning).detail)
        assertEquals(WorkMode.OFFICE, closedWorkday!!.mode)
        assertEquals(Origin.CONFIRMED, closedWorkday.clockOutOrigin)
    }

    @Test fun `remote day`() {
        val fromHome = null.after(BadgeAction.REMOTE, "08:30")
        assertEquals("Da casa dalle 8:30", dayView(fromHome, morning).title)
        assertEquals("Fine 17:15", dayView(fromHome, morning).detail)
        assertEquals(WorkMode.REMOTE, fromHome.after(BadgeAction.CLOCK_OUT, "17:15")!!.mode)
    }

    @Test fun `undoing reopens the day without losing the clock-in`() {
        assertEquals(inOffice, closedWorkday.after(BadgeAction.UNDO_CLOCK_OUT, "17:21"))
    }

    @Test fun `taps out of state change nothing`() {
        assertNull(inOffice.after(BadgeAction.CLOCK_IN, "08:31"))
        assertNull(inOffice.after(BadgeAction.REMOTE, "08:31"))
        assertNull(closedWorkday.after(BadgeAction.CLOCK_OUT, "17:25"))
        assertNull(closedWorkday.after(BadgeAction.CLOCK_IN, "17:25"))
        assertNull(inOffice.after(BadgeAction.UNDO_CLOCK_OUT, "09:00"))
        assertNull(null.after(BadgeAction.CLOCK_OUT, "17:15"))
    }

    @Test fun `negative balance and clock-out before clock-in`() {
        assertEquals("Totale 7:30, saldo -1:15", dayView(inOffice.after(BadgeAction.CLOCK_OUT, "16:00"), morning).detail)
        assertEquals(0, inOffice.after(BadgeAction.CLOCK_OUT, "08:10")!!.total)
    }

    @Test fun `work can still start on an absent day`() {
        val absent = Workday(today, WorkMode.ABSENT, note = "Ferie")
        assertEquals("Assente", dayView(absent, morning).title)
        assertEquals(WorkMode.OFFICE, absent.after(BadgeAction.CLOCK_IN, "08:30")!!.mode)
    }
}
