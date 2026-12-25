package app.badgecheck.domain

import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArrivalTest {
    private val today = LocalDate.of(2026, 12, 22)
    private val prefs = AppSettings()
    private fun at(time: String) = today.atTime(LocalTime.parse(time))
    private fun time(time: String) = LocalTime.parse(time)
    private fun Workday?.after(action: BadgeAction, time: String) = applyAction(action, this, at(time))
    private fun Workday?.event(e: Perimeter, time: String, arrival: String = time, isWorkingDay: Boolean = true) =
        applyPerimeter(e, this, at(time), at(arrival), isWorkingDay, DEFAULT_DURATION)
    private fun alert(g: Workday?, time: String, s: AppSettings = prefs) = currentAlert(g, at(time), s)
    private fun onAlarm(g: Workday?, time: String, s: AppSettings = prefs) = nextAlarm(g, at(time), s)

    private val arrived = null.event(Perimeter.DWELLED, "08:30", "08:28")!!
    private val confirmedDay = arrived.after(BadgeAction.CLOCK_IN, "08:31")!!

    @Test fun `arrival counts as an estimate and schedules the clock-out`() {
        assertNull(null.event(Perimeter.ENTERED, "08:28"))
        assertEquals("In sede dalle 8:28", dayView(arrived, at("08:30")).title)
        assertEquals(AlertType.ARRIVAL, alert(arrived, "08:30"))
        assertEquals(at("17:08"), onAlarm(arrived, "08:30"))
        assertEquals(AlertType.CLOCK_OUT, alert(arrived, "17:13"))
    }

    @Test fun `confirming uses the time of the tap`() {
        assertEquals(time("08:31"), confirmedDay.clockIn)
        assertEquals(Origin.CONFIRMED, confirmedDay.clockInOrigin)
        assertNull(alert(confirmedDay, "08:32"))
        assertNull("doppio tocco", confirmedDay.after(BadgeAction.CLOCK_IN, "08:32"))
        assertFalse(confirmedDay.confirmedLate)
    }

    @Test fun `late confirmation corrected with the arrival time`() {
        val late = arrived.after(BadgeAction.CLOCK_IN, "10:05")!!
        assertTrue(late.confirmedLate)
        val corrected = late.after(BadgeAction.USE_ARRIVAL, "10:06")!!
        assertEquals(time("08:28"), corrected.clockIn)
        assertEquals(Origin.CORRECTED, corrected.clockInOrigin)
        assertNull(corrected.after(BadgeAction.USE_ARRIVAL, "10:07"))
    }

    @Test fun `after a while the arrival can be confirmed as it is`() {
        assertNull(arrived.arrivalToConfirm(at("08:43")))
        assertEquals(time("08:28"), arrived.arrivalToConfirm(at("09:30")))
        val confirmed = arrived.after(BadgeAction.USE_ARRIVAL, "09:30")!!
        assertEquals(time("08:28"), confirmed.clockIn)
        assertEquals(Origin.CONFIRMED, confirmed.clockInOrigin)
        assertEquals(arrived.expectedEnd, confirmed.expectedEnd)
        assertFalse(confirmed.confirmedLate)
        assertNull(confirmed.arrivalToConfirm(at("09:31")))
    }

    @Test fun `the clock-in alert can be snoozed`() {
        val snoozed = arrived.after(BadgeAction.SNOOZE_15, "08:31")!!
        assertNull(alert(snoozed, "08:40"))
        assertEquals(at("08:46"), onAlarm(snoozed, "08:40"))
        assertEquals(AlertType.ARRIVAL, alert(snoozed, "08:46"))
        assertEquals(at("17:13"), snoozed.alertTime)
        assertNull(snoozed.after(BadgeAction.CLOCK_IN, "08:47")!!.snoozedUntil)
    }

    @Test fun `passing by the office leaves no trace`() {
        assertNull(arrived.event(Perimeter.EXITED, "08:40"))
        assertEquals(time("09:00"), arrived.event(Perimeter.EXITED, "09:00")!!.awaySince)
        assertEquals("chi ha confermato resta", time("08:40"), confirmedDay.event(Perimeter.EXITED, "08:40")!!.awaySince)
    }

    @Test fun `lunch out, alert only after 90 minutes`() {
        val away = confirmedDay.event(Perimeter.EXITED, "12:30")!!
        assertNull(alert(away, "12:30"))
        assertEquals(at("14:00"), onAlarm(away, "12:30"))
        assertEquals(AlertType.AWAY, alert(away, "14:00"))
        val returned = away.event(Perimeter.ENTERED, "13:20")!!
        assertNull(returned.awaySince)
        assertEquals(at("17:11"), onAlarm(returned, "13:20"))
        assertEquals(time("12:30"), away.after(BadgeAction.CLOCK_OUT_AT_EXIT, "14:01")!!.clockOut)
    }

    @Test fun `in the last hour the alert is immediate`() {
        assertEquals(AlertType.AWAY, alert(confirmedDay.event(Perimeter.EXITED, "16:16"), "16:16"))
        assertNull(alert(confirmedDay.event(Perimeter.EXITED, "16:15"), "16:15"))
        val snoozed = confirmedDay.after(BadgeAction.SNOOZE_30, "17:16")!!
        assertEquals(AlertType.CLOCK_OUT, alert(snoozed.event(Perimeter.EXITED, "17:20"), "17:20"))
    }

    @Test fun `clock-out never confirmed, the time the office was left counts`() {
        val closedWorkday = estimatedClosing(confirmedDay.event(Perimeter.EXITED, "17:40")!!)
        assertEquals(time("17:40"), closedWorkday.clockOut)
        assertEquals(Origin.ESTIMATED, closedWorkday.clockOutOrigin)
    }

    @Test fun `remote work, absence and closed day ignore the perimeter`() {
        listOf(
            null.after(BadgeAction.REMOTE, "08:30"),
            null.after(BadgeAction.ABSENT, "09:30"),
            confirmedDay.after(BadgeAction.CLOCK_OUT, "17:15"),
        ).forEach { workday ->
            Perimeter.entries.forEach { assertEquals(workday, workday.event(it, "18:00")) }
        }
        assertNull(null.event(Perimeter.DWELLED, "10:00", isWorkingDay = false))
    }

    @Test fun `morning question only on working days`() {
        assertEquals(at("09:30"), onAlarm(null, "00:00"))
        assertEquals(AlertType.MORNING, alert(null, "09:30"))
        assertNull(alert(null, "09:30", prefs.copy(morningQuestion = false)))
        assertNull(alert(null.after(BadgeAction.ABSENT, "09:31"), "09:31"))
        val christmas = LocalDate.of(2026, 12, 25).atTime(9, 30)
        assertNull(currentAlert(null, christmas, prefs))
        assertEquals("Natale" to "Festivo", dayView(null, christmas).run { title to detail })
        assertFalse(prefs.isWorkingDay(LocalDate.of(2026, 12, 27)))
    }

    @Test fun `Italian public holidays`() {
        assertEquals("Lunedì dell’Angelo", publicHoliday(LocalDate.of(2026, 4, 6)))
        assertEquals("Lunedì dell’Angelo", publicHoliday(LocalDate.of(2027, 3, 29)))
        assertEquals("Pasqua", publicHoliday(LocalDate.of(2028, 4, 16)))
        assertEquals("San Francesco", publicHoliday(LocalDate.of(2027, 10, 4)))
        assertNull(publicHoliday(LocalDate.of(2025, 10, 4)))
        assertNull(publicHoliday(today))
    }

    @Test fun `vacation and leave from the calendar`() {
        fun one(title: String, minutes: Int? = null) = absence(listOf(CalendarEvent(title, minutes)), 525)
        assertEquals(Absence("Chiusura collettiva - ferie", null), one("Chiusura collettiva - ferie"))
        assertEquals(Absence("PAR", 240), one("PAR", 240))
        assertEquals(Absence("PAR", null), one("PAR", 540))
        assertNull(one("Partita di calcetto"))
        assertNull(one("Cena da par suo"))
        assertEquals(480, absence(listOf(CalendarEvent("PAR", 240), CalendarEvent("PAR", 240)), 525)!!.minutes)
    }

    @Test fun `working on a vacation day clears the reason`() {
        val vacation = Workday(today, WorkMode.ABSENT, note = "Ferie")
        assertNull(vacation.after(BadgeAction.CLOCK_IN, "08:30")!!.note)
    }

    @Test fun `absences of the period without weekends and holidays`() {
        val par = listOf(CalendarEvent("PAR", null))
        val foundDays = absences((21..31).associate { LocalDate.of(2026, 12, it) to par }, prefs)
        assertEquals(listOf(21, 22, 23, 24, 28, 29, 30, 31), foundDays.keys.map { it.dayOfMonth })
        assertTrue(absences(mapOf(today to listOf(CalendarEvent("Dentista", 60))), prefs).isEmpty())
        assertEquals("Ferie", absenceType("Chiusura collettiva ferie"))
        assertEquals("PAR", absenceType("PAR"))
        assertNull(absenceType("Visita medica"))
    }

    @Test fun `the selected calendar is found again even with another id`() {
        val work = PhoneCalendar(5, "Lavoro", "a@b.it")
        val savedDay = prefs.copy(calendar = 5, calendarKey = work.key)
        assertEquals(work, selectedCalendar(savedDay, listOf(work)))
        // New phone: id 5 belongs to another calendar.
        val other = PhoneCalendar(5, "Festività", "a@b.it")
        val moved = work.copy(id = 9)
        assertEquals(moved, selectedCalendar(savedDay, listOf(other, moved)))
        assertNull(selectedCalendar(savedDay, listOf(other)))
        // Selection made before the key existed.
        assertEquals(work, selectedCalendar(prefs.copy(calendar = 5), listOf(work)))
    }

    private fun stillImage(workday: Workday?, time: String): Workday? {
        val now = today.atTime(LocalTime.parse(time))
        return applyPerimeter(Perimeter.DWELLED, workday, now, now, true, 525)
    }

    @Test fun `at the office on a vacation day it asks, but stays absent until confirmed`() {
        val arrived = stillImage(Workday(today, WorkMode.ABSENT, note = "Ferie"), "08:30")!!
        val now = today.atTime(8, 32)
        assertEquals(WorkMode.ABSENT, arrived.mode)
        assertEquals(AlertType.ARRIVAL, currentAlert(arrived, now, prefs))
        val confirmed = applyAction(BadgeAction.CLOCK_IN, arrived, now)!!
        assertEquals(WorkMode.OFFICE, confirmed.mode)
        assertNull(confirmed.note)
        val snoozedDay = applyAction(BadgeAction.SNOOZE_15, arrived, now)!!
        assertNull(currentAlert(snoozedDay, now, prefs))
        assertEquals(today.atTime(8, 47), nextAlarm(snoozedDay, now, prefs))
        val exited = applyPerimeter(Perimeter.EXITED, arrived, now, now, true, 525)
        assertNull(currentAlert(exited, now, prefs))
    }

    @Test fun `Absent picked by hand silences the arrival too`() {
        val absent = Workday(today, WorkMode.ABSENT)
        assertEquals(absent, stillImage(absent, "08:30"))
    }

    @Test fun `whoever is still at the office after midnight does not start a day`() {
        assertNull(stillImage(null, "00:02"))
        assertEquals(LocalTime.of(5, 30), stillImage(null, "05:30")!!.clockIn)
    }

    @Test fun `the morning question waits for the leave to end`() {
        fun time(vararg events: CalendarEvent) = questionTime(events.toList(), prefs)
        assertEquals(LocalTime.of(9, 30), time())
        assertEquals(LocalTime.of(13, 0), time(CalendarEvent("PAR", 240, 510)))
        assertEquals(LocalTime.of(9, 30), time(CalendarEvent("PAR", 240, 795), CalendarEvent("Dentista", 240, 510)))
        assertEquals(LocalTime.of(12, 30), time(CalendarEvent("PAR", 60, 660), CalendarEvent("PAR", 120, 540)))
    }
}
