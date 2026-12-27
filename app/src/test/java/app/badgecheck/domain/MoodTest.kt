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
    private fun by(workday: Workday?, time: String, date: LocalDate = tuesday, party: Boolean = false) = mood(workday, at(time, date), AppSettings(), party)
    private val openWorkday = applyAction(BadgeAction.CLOCK_IN, null, at("08:30"))!!

    @Test fun `the day goes from good morning to good night`() {
        val closedWorkday = applyAction(BadgeAction.CLOCK_OUT, openWorkday, at("17:15"))
        assertEquals(Mood.NIGHT, by(null, "04:59"))
        assertEquals(Mood.GREETING, by(null, "05:00"))
        assertEquals(Mood.WORK, by(openWorkday, "10:00"))
        assertEquals(Mood.PARTY, by(closedWorkday, "17:15", party = true))
        assertTrue(by(closedWorkday, "17:15").leisure)
        assertEquals(Mood.NIGHT, by(closedWorkday, "22:00"))
    }

    @Test fun `whoever works late does not sleep`() = assertEquals(Mood.WORK, by(openWorkday, "23:30"))

    @Test fun `the party lasts ten seconds, even in the evening, and never comes before the clock-out`() {
        val late = applyAction(BadgeAction.CLOCK_OUT, openWorkday, at("22:30"))
        assertEquals(Mood.PARTY, by(late, "22:30", party = true))
        assertEquals(Mood.NIGHT, by(late, "22:30"))
        assertEquals(at("22:30").plusSeconds(10), nextMoodChange(at("22:30"), Mood.PARTY, AppSettings(lunch = false)))
        assertTrue(by(late, "18:00").leisure)
        assertEquals(Mood.WORK, by(openWorkday, "17:15", party = true))
    }

    @Test fun `holidays, vacation and afternoons without a clock-in are free time`() {
        assertTrue(by(null, "09:00", christmas).leisure)
        assertTrue(by(Workday(tuesday, WorkMode.ABSENT, note = "Ferie"), "09:00").leisure)
        assertTrue(by(null, "14:00").leisure)
    }

    @Test fun `lunch is only for whoever is working, and never hides the clock-out`() {
        assertEquals(Mood.WORK, by(openWorkday, "12:59"))
        assertEquals(Mood.LUNCH, by(openWorkday, "13:00"))
        assertEquals(Mood.LUNCH, by(openWorkday, "13:59"))
        assertEquals(Mood.WORK, by(openWorkday, "14:00"))
        assertEquals(Mood.GREETING, by(null, "13:30"))
        assertTrue(by(null, "13:30", christmas).leisure)
        val short = applyAction(BadgeAction.CLOCK_IN, null, at("08:30"), 270)!!
        assertEquals(Mood.WORK, by(short, "13:00"))
        assertEquals(Mood.WORK, mood(openWorkday, at("13:30"), AppSettings(lunch = false)))
        val early = AppSettings(lunchStart = LocalTime.of(12, 30), lunchEnd = LocalTime.of(13, 15))
        assertEquals(Mood.LUNCH, mood(openWorkday, at("12:30"), early))
        assertEquals(Mood.WORK, mood(openWorkday, at("13:15"), early))
        assertEquals(at("12:30"), nextMoodChange(at("10:00"), Mood.WORK, early))
        assertEquals(at("13:15"), nextMoodChange(at("12:30"), Mood.LUNCH, early))
    }

    @Test fun `the next change is always in the future`() {
        val (sunrise, sunset) = sun(tuesday)
        fun leisure(moment: java.time.LocalDateTime) = nextMoodChange(moment, Mood.BOOK, AppSettings(lunch = false))
        assertEquals(at("05:00"), nextMoodChange(at("00:00"), Mood.NIGHT, AppSettings(lunch = false)))
        assertEquals(at("05:45"), leisure(at("05:00")))
        assertEquals(at("14:00"), leisure(at("13:15")))
        assertEquals(at("14:45"), leisure(at("14:00")))
        assertEquals(at("22:00"), leisure(at("21:30")))
        assertEquals(at("05:00", tuesday.plusDays(1)), nextMoodChange(at("22:00"), Mood.NIGHT, AppSettings(lunch = false)))
        // At work the mascot does not change: only the sky does.
        val changes = listOf(sunrise.minusMinutes(20), sunrise, sunrise.plusMinutes(20), at("14:00"), sunset.minusMinutes(20), sunset, sunset.plusMinutes(20), at("22:00"))
        assertEquals(changes, generateSequence(at("05:00")) { nextMoodChange(it, Mood.WORK, AppSettings(lunch = false)) }.drop(1).take(changes.size).toList())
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

    @Test fun `the sky goes through sunset and dusk, and back at dawn`() {
        for (day in 0L..364L) {
            val date = tuesday.plusDays(day)
            val skies = (0L until 1440L).map { sky(date.atStartOfDay().plusMinutes(it)) }
            val order = skies.filterIndexed { n, sky -> n == 0 || skies[n - 1] != sky }
            assertEquals(listOf(Sky.NIGHT, Sky.DUSK, Sky.SUNSET, Sky.DAY, Sky.SUNSET, Sky.DUSK, Sky.NIGHT), order)
            // The widget wakes up at every change.
            var now = date.atTime(5, 0)
            val seen = mutableListOf(sky(now))
            while (now.toLocalDate() == date) {
                now = nextMoodChange(now, Mood.WORK, AppSettings())
                sky(now).let { if (it != seen.last()) seen += it }
            }
            assertEquals(order, seen)
            // Whoever sleeps, sleeps in the dark.
            assertEquals(Sky.NIGHT, sky(date.atTime(22, 0)))
        }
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
        // Guitar and bubbles are bought with nuggets: until then they are not there to play with.
        assertEquals(Mood.entries.filter { it.leisure }.toSet() - Mood.GUITAR - Mood.BUBBLES, seen)
    }

    @Test fun `a pastime bought joins the rotation, and leaves it when put away`() {
        fun day(prefs: AppSettings, date: LocalDate = tuesday): List<Mood> {
            val vacation = Workday(date, WorkMode.ABSENT, note = "Ferie")
            return (300L until 1320L step 45L).map { mood(vacation, date.atStartOfDay().plusMinutes(it), prefs) }
        }
        fun year(prefs: AppSettings) = (0L..364L).flatMap { day(prefs, tuesday.plusDays(it)) }.toSet()
        val all = AppSettings(pastimes = Pastime.entries.toSet())
        assertEquals(Mood.entries.filter { it.leisure }.toSet(), year(all))
        // In turn like the others: never the same twice in a row, and bubbles by night too.
        for (date in listOf(tuesday, tuesday.plusMonths(6))) day(all, date).zipWithNext { before, after -> assertTrue("$date $before", before != after) }
        assertTrue(Mood.BUBBLES in day(all).takeLast(6))
        val guitarOnly = AppSettings(pastimes = setOf(Pastime.GUITAR))
        assertTrue(Mood.GUITAR in year(guitarOnly))
        assertTrue(Mood.BUBBLES !in year(guitarOnly))
        assertEquals(year(AppSettings()), year(all.copy(pastimesAway = Pastime.entries.toSet())))
        // Whoever buys nothing keeps the days as they were.
        assertEquals(day(AppSettings()), day(all.copy(pastimesAway = Pastime.entries.toSet())))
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
