package app.badgecheck.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DurationTest {
    private val thursday = LocalDate.of(2026, 12, 17)
    private val friday = thursday.plusDays(1)
    private val shortFriday = AppSettings(durationByDay = true).withDuration(DayOfWeek.FRIDAY, 300)

    @Test fun `each day has its own duration`() {
        assertEquals(525, shortFriday.durationOn(thursday))
        assertEquals(300, shortFriday.durationOn(friday))
    }

    @Test fun `turned off, one duration applies but the others are kept`() {
        val off = shortFriday.copy(durationByDay = false)
        assertEquals(525, off.durationOn(friday))
        assertEquals(300, off.copy(durationByDay = true).durationOn(friday))
    }

    @Test fun `a day set back to the common duration follows it again`() {
        val back = shortFriday.withDuration(DayOfWeek.FRIDAY, 525)
        assertEquals(480, back.copy(duration = 480).durationOn(friday))
    }

    @Test fun `on a short day alert and balance follow the short duration`() {
        val open = applyAction(BadgeAction.CLOCK_IN, null, friday.atTime(8, 30), shortFriday.durationOn(friday))!!
        assertEquals(friday.atTime(13, 30), open.expectedEnd)
        assertEquals(friday.atTime(13, 25), nextAlarm(open, friday.atTime(9, 0), shortFriday))
        assertEquals(10, applyAction(BadgeAction.CLOCK_OUT, open, friday.atTime(13, 40))!!.balance)
    }

    @Test fun `leave as long as a short day is a full absence only that day`() {
        val leave = listOf(CalendarEvent("PAR", 300))
        val found = absences(mapOf(thursday to leave, friday to leave), shortFriday)
        assertEquals(300, found.getValue(thursday).minutes)
        assertNull(found.getValue(friday).minutes)
    }

    @Test fun `leave on a past day is measured against the duration it had`() {
        val past = Workday(friday, WorkMode.OFFICE, LocalTime.of(8, 30), LocalTime.of(12, 15), expectedMinutes = 225, leave = 300)
        assertEquals(past, past.withLeave(listOf(CalendarEvent("PAR", 300))))
        assertEquals(525, past.withLeave(emptyList()).expectedMinutes)
    }
}
