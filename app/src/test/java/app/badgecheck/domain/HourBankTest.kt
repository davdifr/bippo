package app.badgecheck.domain

import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HourBankTest {
    private val monday = LocalDate.of(2026, 12, 14)
    private fun day(offset: Long, clockIn: String, clockOut: String?) =
        Workday(monday.plusDays(offset), WorkMode.OFFICE, LocalTime.parse(clockIn), clockOut?.let(LocalTime::parse))

    @Test fun `builds up, uses up, goes negative and recovers`() {
        val history = mutableListOf(day(0, "08:30", "18:00"))
        assertEquals(45, hourBank(history).minutes)
        history += day(1, "08:30", "16:30")
        assertEquals(0, hourBank(history).minutes)
        history += day(2, "08:30", "16:45")
        assertEquals(-30, hourBank(history).minutes)
        history += day(3, "08:30", "17:45")
        assertEquals(0, hourBank(history).minutes)
    }

    @Test fun `open days, absences and Saturdays do not count`() {
        val absent = Workday(monday.plusDays(1), WorkMode.ABSENT)
        val history = listOf(day(0, "08:30", null), absent, day(5, "09:00", "13:00").copy(workingDay = false))
        assertEquals(0, hourBank(history).minutes)
    }

    private fun at(time: String) = monday.atTime(LocalTime.parse(time))
    private fun exited(time: String) =
        applyPerimeter(Perimeter.EXITED, day(0, "08:30", null).copy(clockInOrigin = Origin.CONFIRMED), at(time), at(time), true, 525)

    @Test fun `clock-out tapped from home counts from when the office was left`() {
        val closedWorkday = applyAction(BadgeAction.CLOCK_OUT, exited("17:20"), at("19:00"))!!
        assertEquals(LocalTime.of(17, 20), closedWorkday.clockOut)
        assertEquals(5, hourBank(listOf(closedWorkday)).minutes)
        assertTrue(closedWorkday.clockOutBackdated(at("19:00")))
        assertFalse(closedWorkday.clockOutBackdated(at("17:25")))
        // Undoing means back to work: next time the tap is what counts.
        val reopened = applyAction(BadgeAction.UNDO_CLOCK_OUT, closedWorkday, at("19:01"))
        assertEquals(LocalTime.of(19, 5), applyAction(BadgeAction.CLOCK_OUT, reopened, at("19:05"))!!.clockOut)
    }

    @Test fun `a lunch whose return went undetected does not close the day at noon`() {
        assertEquals(LocalTime.of(17, 15), applyAction(BadgeAction.CLOCK_OUT, exited("12:30"), at("17:15"))!!.clockOut)
    }

    @Test fun `leave added, changed and removed after clocking in`() {
        val shortDay = day(0, "08:30", "13:15")
        assertEquals(-240, shortDay.balance)
        val withPar = shortDay.withLeave(240)
        assertEquals(0, withPar.balance)
        assertEquals(withPar, withPar.withLeave(240))
        assertEquals(-120, withPar.withLeave(120).balance)
        assertEquals(shortDay, withPar.withLeave(0))
        // Old rows: it is unknown whether the leave had already been taken off.
        assertEquals(-240, shortDay.copy(leave = null).withLeave(240).balance)
    }

    @Test fun `an estimated time leaves the total uncertain until corrected`() {
        val estimatedWorkday = estimatedClosing(day(0, "08:30", null))
        assertEquals(HourBank(0, listOf(monday)), hourBank(listOf(estimatedWorkday)))
        assertEquals("circa +0:00", hourBank(listOf(estimatedWorkday)).text)
        val corrected = applyEdit(editOf(estimatedWorkday).copy(clockOut = LocalTime.of(18, 0)), estimatedWorkday, monday, 525)
        assertEquals(HourBank(45, emptyList()), hourBank(listOf(corrected)))
    }

    @Test fun `Saturday has no balance, not even in the totals`() {
        val saturday = day(5, "09:00", "13:00").copy(workingDay = false)
        assertEquals(0, summary(listOf(saturday)).balance)
        assertEquals("Totale 4:00", dayView(saturday, at("18:00")).detail)
    }
}
