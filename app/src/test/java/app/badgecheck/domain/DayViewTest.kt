package app.badgecheck.domain

import java.time.LocalDate
import java.time.MonthDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    @Test
    fun `an ordinary day with nothing recorded is not clocked in`() {
        val dayView = dayView(null, today.atTime(8, 0))
        assertEquals("Non timbrato", dayView.title)
        assertNull(dayView.detail)
        assertFalse(dayView.dayOff)
    }

    @Test
    fun `a holiday goes by its name, in short where room is tight`() {
        val christmas = dayView(null, LocalDate.of(2026, 12, 25).atTime(10, 0))
        assertEquals("Natale" to "Festivo", christmas.title to christmas.detail)
        assertEquals("Natale Festivo", christmas.description)
        assertTrue(christmas.dayOff)
        val republic = dayView(null, LocalDate.of(2027, 6, 2).atTime(10, 0))
        assertEquals("Festa della Repubblica" to "2 giugno", republic.title to republic.shortTitle)
        assertEquals("Pasquetta", dayView(null, LocalDate.of(2027, 3, 29).atTime(10, 0)).shortTitle)
        // On a Saturday too: the holiday says more than the day off.
        assertEquals("Santo Stefano", dayView(null, LocalDate.of(2026, 12, 26).atTime(10, 0)).title)
    }

    @Test
    fun `a day off is a day off, and whoever works anyway can still clock in`() {
        val sunday = dayView(null, LocalDate.of(2026, 12, 20).atTime(10, 0))
        assertEquals("Giorno libero", sunday.title)
        assertNull(sunday.detail)
        assertTrue(sunday.dayOff)
        assertEquals(listOf(BadgeAction.CLOCK_IN, BadgeAction.REMOTE), sunday.buttons.map { it.action })
        // For whoever works on Sundays it is a day like any other.
        val shifts = AppSettings(workingDays = java.time.DayOfWeek.entries.toSet())
        assertEquals("Non timbrato", dayView(null, LocalDate.of(2026, 12, 20).atTime(10, 0), shifts).title)
        // Once at work, it is a working day like the others.
        val working = applyAction(BadgeAction.CLOCK_IN, null, LocalDate.of(2026, 12, 25).atTime(8, 30))!!
        assertFalse(dayView(working, LocalDate.of(2026, 12, 25).atTime(10, 0)).dayOff)
    }

    @Test
    fun `a day marked as off is one, and is no absence`() {
        val bridge = Workday(today, WorkMode.ABSENT, note = "Giorno libero")
        val dayView = dayView(bridge, today.atTime(10, 0))
        assertEquals("Giorno libero" to null, dayView.title to dayView.detail)
        assertTrue(dayView.dayOff)
        assertEquals(listOf(BadgeAction.CLOCK_IN, BadgeAction.REMOTE), dayView.buttons.map { it.action })
        assertNull(currentAlert(bridge, today.atTime(9, 30), AppSettings()))
        assertTrue(AppSettings(water = true).isFree(bridge, today))
        assertEquals(0 to 1, summary(listOf(bridge)).absences to summary(listOf(bridge.copy(note = "Ferie"))).absences)
        // Set aside in advance too: an absence needs no times, whatever the date.
        val edit = DayEdit(WorkMode.ABSENT, null, null, "Giorno libero")
        assertNull(edit.error(today.plusDays(7), today.atTime(10, 0)))
        assertTrue(applyEdit(edit, null, today.plusDays(7), 525).isDayOff)
        // It pays like any day of rest that was due, but not before it comes.
        assertEquals(0, nuggets(listOf(openWorkday.copy(date = today.minusDays(1)), bridge.copy(date = today.plusDays(1))), today))
    }

    @Test
    fun `the patron saint's day is a holiday only once chosen`() {
        val ambrose = LocalDate.of(2026, 12, 7)
        val milan = AppSettings(patron = MonthDay.of(12, 7))
        assertTrue(AppSettings().isWorkingDay(ambrose))
        assertEquals("Non timbrato", dayView(null, ambrose.atTime(10, 0)).title)
        assertFalse(milan.isWorkingDay(ambrose))
        assertTrue(milan.isWorkingDay(ambrose.plusDays(2)))
        val dayView = dayView(null, ambrose.atTime(10, 0), milan)
        assertEquals(Triple("Santo patrono", "Festivo", "Patrono"), Triple(dayView.title, dayView.detail, dayView.shortTitle))
        assertNull(currentAlert(null, ambrose.atTime(9, 30), milan))
        // Where it falls on a national holiday, that one keeps its name.
        assertEquals("Natale", dayView(null, LocalDate.of(2026, 12, 25).atTime(10, 0), AppSettings(patron = MonthDay.of(12, 25))).title)
        // Leave and vacation still win: the day is an absence.
        assertEquals("Assente", dayView(Workday(ambrose, WorkMode.ABSENT, note = "Ferie"), ambrose.atTime(10, 0), milan).title)
    }
}
