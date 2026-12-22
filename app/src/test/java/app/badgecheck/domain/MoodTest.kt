package app.badgecheck.domain

import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoodTest {
    private val tuesday = LocalDate.of(2026, 12, 22)
    private val christmas = LocalDate.of(2026, 12, 25)
    private fun at(time: String, date: LocalDate = tuesday) = date.atTime(LocalTime.parse(time))
    private fun by(workday: Workday?, time: String, date: LocalDate = tuesday) = mood(workday, at(time, date), AppSettings())
    private val openWorkday = applyAction(BadgeAction.CLOCK_IN, null, at("08:30"))!!

    @Test fun `the day goes from good morning to good night`() {
        val closedWorkday = applyAction(BadgeAction.CLOCK_OUT, openWorkday, at("17:15"))
        assertEquals(Mood.NIGHT, by(null, "04:59"))
        assertEquals(Mood.GREETING, by(null, "05:00"))
        assertEquals(Mood.WORK, by(openWorkday, "10:00"))
        assertEquals(Mood.PARTY, by(closedWorkday, "17:15"))
        assertEquals(Mood.PARTY, by(closedWorkday, "17:19"))
        assertTrue(by(closedWorkday, "17:20").leisure)
        assertEquals(Mood.NIGHT, by(closedWorkday, "22:00"))
    }

    @Test fun `whoever works late does not sleep`() = assertEquals(Mood.WORK, by(openWorkday, "23:30"))

    @Test fun `the party lasts five minutes, even in the evening, and never comes before the clock-out`() {
        val late = applyAction(BadgeAction.CLOCK_OUT, openWorkday, at("22:30"))
        assertEquals(Mood.PARTY, by(late, "22:31"))
        assertEquals(Mood.NIGHT, by(late, "22:35"))
        assertEquals(at("22:35"), nextMoodChange(at("22:30"), Mood.PARTY))
        assertTrue(by(late, "18:00").leisure)
        assertEquals(Mood.WORK, by(openWorkday, "17:15"))
    }

    @Test fun `holidays, vacation and afternoons without a clock-in are free time`() {
        assertTrue(by(null, "09:00", christmas).leisure)
        assertTrue(by(Workday(tuesday, WorkMode.ABSENT, note = "Ferie"), "09:00").leisure)
        assertTrue(by(null, "14:00").leisure)
    }

    @Test fun `the next change is always in the future`() {
        val (sunrise, sunset) = sun(tuesday)
        fun leisure(moment: java.time.LocalDateTime) = nextMoodChange(moment, Mood.BOOK)
        assertEquals(at("05:00"), nextMoodChange(at("00:00"), Mood.NIGHT))
        assertEquals(at("05:45"), leisure(at("05:00")))
        assertEquals(at("14:00"), leisure(at("13:15")))
        assertEquals(at("14:45"), leisure(at("14:00")))
        assertEquals(at("22:00"), leisure(at("21:30")))
        assertEquals(at("05:00", tuesday.plusDays(1)), nextMoodChange(at("22:00"), Mood.NIGHT))
        // At work the mascot does not change: only the sky does.
        assertEquals(sunrise, nextMoodChange(at("05:00"), Mood.WORK))
        assertEquals(at("14:00"), nextMoodChange(sunrise, Mood.WORK))
        assertEquals(sunset, nextMoodChange(at("14:00"), Mood.WORK))
        assertEquals(at("22:00"), nextMoodChange(sunset, Mood.WORK))
    }

    @Test fun `sunrise and sunset match those of Rome within a few minutes`() {
        fun nearby(expected: String, actual: java.time.LocalDateTime) =
            assertTrue("$expected e $actual", kotlin.math.abs(java.time.Duration.between(actual, actual.toLocalDate().atTime(LocalTime.parse(expected))).toMinutes()) <= 8)
        for ((date, sunrise, sunset) in listOf(
            Triple(LocalDate.of(2026, 12, 21), "07:34", "16:42"),
            Triple(LocalDate.of(2026, 6, 21), "05:35", "20:48"),
            Triple(LocalDate.of(2026, 3, 20), "06:13", "18:21"),
        )) {
            nearby(sunrise, sun(date).first)
            nearby(sunset, sun(date).second)
        }
        assertTrue(isDark(at("07:00")))
        assertTrue(!isDark(at("12:00")))
        assertTrue(isDark(at("18:00")))
    }

    @Test fun `pastimes alternate and the ball stays home in the dark`() {
        val seen = mutableSetOf<Mood>()
        for (day in 0L..364L) {
            val date = tuesday.plusDays(day)
            val vacation = Workday(date, WorkMode.ABSENT, note = "Ferie")
            var before: Mood? = null
            for (minutes in 300L until 1320L step 45L) {
                val start = date.atStartOfDay().plusMinutes(minutes)
                val first = mood(vacation, start, AppSettings())
                assertTrue("$start $first", first != before)
                for (increment in 0L until minOf(45L, 1320L - minutes) step 5L) {
                    val time = start.plusMinutes(increment)
                    val mood = mood(vacation, time, AppSettings())
                    assertTrue("$time $mood", mood.leisure && (mood != Mood.BALL || !isDark(time)))
                    before = mood
                }
                seen += first
            }
        }
        assertEquals(Mood.entries.filter { it.leisure }.toSet(), seen)
    }

    @Test fun `the day bar goes from clock-in to clock-out and no further`() {
        assertEquals(0f, openWorkday.progress(at("08:30"))!!, 0f)
        assertEquals(0f, openWorkday.progress(at("08:00"))!!, 0f)
        assertEquals(0.4f, openWorkday.progress(at("12:00"))!!, 0.001f)
        assertEquals(1f, openWorkday.progress(at("17:15"))!!, 0f)
        assertEquals(1f, openWorkday.progress(at("19:00"))!!, 0f)
        assertNull(Workday(tuesday, WorkMode.ABSENT).progress(at("12:00")))
    }

    @Test fun `the widget highlights the clock-out only while the day is open`() {
        assertEquals("17:15", dayView(openWorkday, at("10:00")).highlight?.time)
        assertNull(dayView(openWorkday, at("17:15")).highlight)
        assertNull(dayView(null, at("08:00")).highlight)
    }
}
