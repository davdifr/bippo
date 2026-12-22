package app.badgecheck.domain

import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AlertsTest {
    private val today = LocalDate.of(2026, 12, 22)
    private val prefs = AppSettings()
    private val midnight = today.plusDays(1).atStartOfDay()
    private fun at(time: String) = today.atTime(LocalTime.parse(time))
    private fun Workday?.after(action: BadgeAction, time: String) = applyAction(action, this, at(time))
    private val inOffice = null.after(BadgeAction.CLOCK_IN, "08:30")!!
    private fun onAlarm(g: Workday?, time: String, i: AppSettings = prefs) = nextAlarm(g, at(time), i)

    @Test fun `heads-up, clock-out and then a repeat every 15 minutes`() {
        assertEquals(at("17:10"), onAlarm(inOffice, "08:30"))
        assertEquals(at("17:15"), onAlarm(inOffice, "17:10"))
        assertEquals(at("17:30"), onAlarm(inOffice, "17:15"))
        assertEquals(at("17:45"), onAlarm(inOffice, "17:30:20"))
        assertEquals(at("17:15"), onAlarm(inOffice, "08:30", prefs.copy(headsUp = false)))
        assertEquals(at("16:55"), onAlarm(inOffice, "08:30", prefs.copy(leadMinutes = 20)))
    }

    @Test fun `what to show at each moment`() {
        assertNull(currentAlert(inOffice, at("17:09"), prefs))
        assertEquals(AlertType.HEADS_UP, currentAlert(inOffice, at("17:10"), prefs))
        assertNull(currentAlert(inOffice, at("17:10"), prefs.copy(headsUp = false)))
        assertEquals(AlertType.CLOCK_OUT, currentAlert(inOffice, at("17:15"), prefs))
        assertNull(currentAlert(inOffice.after(BadgeAction.CLOCK_OUT, "17:00"), at("17:15"), prefs))
    }

    @Test fun `snoozing moves the alert without another heads-up`() {
        val snoozedDay = inOffice.after(BadgeAction.SNOOZE_30, "17:16:40")!!
        assertEquals(at("17:46"), onAlarm(snoozedDay, "17:17"))
        assertNull(currentAlert(snoozedDay, at("17:45"), prefs))
        assertEquals("Uscita 17:15, avviso 17:46", dayView(snoozedDay, at("17:20")).detail)
        assertEquals(AlertType.CLOCK_OUT, currentAlert(snoozedDay, at("17:46"), prefs))
        assertEquals(at("18:01"), onAlarm(snoozedDay, "17:46"))
        assertNull("doppio tocco", snoozedDay.after(BadgeAction.SNOOZE_30, "17:17"))
        assertNull("troppo presto", inOffice.after(BadgeAction.SNOOZE_15, "17:00"))
    }

    @Test fun `once the day is closed only midnight is left`() {
        val closedWorkday = inOffice.after(BadgeAction.SNOOZE_15, "17:15").after(BadgeAction.CLOCK_OUT, "17:20")!!
        assertNull(closedWorkday.snoozedUntil)
        assertEquals(midnight, onAlarm(closedWorkday, "17:20"))
        assertEquals(midnight, onAlarm(null, "17:20"))
    }

    @Test fun `after the last alert midnight is left`() {
        assertEquals(midnight, onAlarm(inOffice, "23:50"))
        assertEquals(midnight, onAlarm(inOffice.after(BadgeAction.SNOOZE_60, "23:30"), "23:31"))
        val evening = null.after(BadgeAction.CLOCK_IN, "16:00")!!
        assertEquals(midnight, onAlarm(evening, "16:00"))
        assertNull(currentAlert(evening, at("16:01"), prefs))
    }

    @Test fun `estimated closing`() {
        val closedWorkday = estimatedClosing(inOffice.after(BadgeAction.SNOOZE_15, "17:15")!!)
        assertEquals(LocalTime.of(17, 15), closedWorkday.clockOut)
        assertEquals(Origin.ESTIMATED, closedWorkday.clockOutOrigin)
        assertEquals(0, closedWorkday.balance)
        assertNull(closedWorkday.snoozedUntil)
        assertEquals(LocalTime.of(23, 59), estimatedClosing(null.after(BadgeAction.CLOCK_IN, "16:00")!!).clockOut)
    }

    @Test fun `texts at clock-out time`() {
        val office = dayView(inOffice, at("17:15"))
        assertEquals("Timbra l’uscita", office.title)
        assertEquals(listOf("Uscita", "+15", "+30", "+1h"), office.buttons.map { it.label })
        val home = dayView(null.after(BadgeAction.REMOTE, "08:30"), at("17:15"))
        assertEquals("Hai finito di lavorare?", home.title)
        assertEquals("Fine", home.buttons.first().label)
    }

    @Test fun `the chosen duration applies to the day being opened`() {
        assertEquals(480, applyAction(BadgeAction.CLOCK_IN, null, at("08:30"), 480)!!.expectedMinutes)
        assertEquals(DEFAULT_DURATION, applyAction(BadgeAction.CLOCK_OUT, inOffice, at("17:00"), 480)!!.expectedMinutes)
    }

    @Test fun `short texts for the small widget`() {
        fun brief(g: Workday?, time: String) = dayView(g, at(time)).run { shortTitle to shortDetail }
        assertEquals("Non timbrato" to null, brief(null, "08:00"))
        assertEquals("Entrato 8:30" to "Uscita 17:15", brief(inOffice, "09:00"))
        assertEquals("Entrato 8:30" to "Avviso 17:30", brief(inOffice.after(BadgeAction.SNOOZE_15, "17:15"), "17:16"))
        assertEquals("Uscita?" to "Ore 17:15", brief(inOffice, "17:15"))
        assertEquals("Assente, PAR" to null, brief(Workday(today, WorkMode.ABSENT, note = "PAR"), "09:00"))
        assertEquals("Da casa 8:30" to "Fine 17:15", brief(null.after(BadgeAction.REMOTE, "08:30"), "09:00"))
        assertEquals("8:30–17:20" to "8:50 (+0:05)", brief(inOffice.after(BadgeAction.CLOCK_OUT, "17:20"), "17:21"))
    }

    @Test
    fun `on vacation or leave it does not offer to clock in`() {
        fun buttons(note: String?) = dayView(Workday(today, WorkMode.ABSENT, note = note), today.atTime(9, 0)).buttons.map { it.action }
        assertEquals(emptyList<BadgeAction>(), buttons("Ferie"))
        assertEquals(emptyList<BadgeAction>(), buttons("PAR"))
        assertEquals(listOf(BadgeAction.CLOCK_IN, BadgeAction.REMOTE), buttons("Visita medica"))
        assertEquals(listOf(BadgeAction.CLOCK_IN, BadgeAction.REMOTE), buttons(null))
    }
}
