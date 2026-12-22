package app.badgecheck.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DayViewTest {
    private val today = LocalDate.of(2026, 12, 22)
    private val openWorkday = applyAction(BadgeAction.CLOCK_IN, null, today.atTime(8, 30))!!

    @Test
    fun `while open there is only the clock-out`() {
        val dayView = dayView(openWorkday, today.atTime(10, 0))
        assertEquals(listOf(BadgeAction.CLOCK_OUT), dayView.buttons.map { it.action })
        assertFalse(dayView.isClosed)
    }

    @Test
    fun `at clock-out time it can also be snoozed`() {
        val dayView = dayView(openWorkday, today.atTime(17, 15))
        assertTrue(dayView.alert)
        assertEquals(listOf(BadgeAction.CLOCK_OUT) + SNOOZE_BUTTONS.map { it.action }, dayView.buttons.map { it.action })
    }

    @Test
    fun `once the day is closed there is nothing left to do`() {
        val dayView = dayView(applyAction(BadgeAction.CLOCK_OUT, openWorkday, today.atTime(17, 20)), today.atTime(17, 20))
        assertTrue(dayView.isClosed)
        assertTrue(dayView.buttons.isEmpty())
        assertEquals("8:30–17:20 Totale 8:50, saldo +0:05", dayView.description)
    }

    @Test
    fun `no clocking in on vacation`() {
        val vacation = Workday(today, WorkMode.ABSENT, note = "Ferie")
        assertTrue(dayView(vacation, today.atTime(10, 0)).buttons.isEmpty())
    }
}
