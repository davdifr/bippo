package app.badgecheck.domain

import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WaterTest {
    /** Nine to seven, six glasses: one every 100 minutes. */
    private val prefs = AppSettings(water = true)
    private val none = WaterReminder()

    private fun at(time: String, day: Int = 24): LocalDateTime = LocalDateTime.of(2026, 12, day, 0, 0).with(LocalTime.parse(time))

    private fun glasses(vararg times: String, goal: Int = 6) = times.map { Glass(at(it), goal) }

    @Test
    fun `asks at the start, then after each glass`() {
        assertEquals(at("09:00"), nextDrink(emptyList(), none, at("07:00"), prefs))
        assertEquals(at("11:10"), nextDrink(glasses("09:30"), none, at("09:31"), prefs))
        // An early glass does not bring the first reminder before the start.
        assertEquals(at("09:00"), nextDrink(glasses("06:00"), none, at("06:01"), prefs))
    }

    @Test
    fun `on a day off it keeps quiet, unless one is at work`() {
        val christmas = at("10:00", 25)
        assertTrue(prefs.isFree(null, christmas.toLocalDate()))
        assertEquals(at("09:00", 26), nextDrink(emptyList(), none, christmas, prefs, free = true))
        assertEquals(NextGlass.Free, nextGlass(emptyList(), none, christmas, prefs, free = true))
        // The glasses count all the same, up to the goal.
        assertEquals(NextGlass.Done, nextGlass(glasses("09:00", "09:10", "09:20", "09:30", "09:40", "09:50"), none, at("10:00"), prefs, free = true))
        val working = Workday(christmas.toLocalDate(), WorkMode.OFFICE, clockIn = LocalTime.of(8, 30))
        assertFalse(prefs.isFree(working, christmas.toLocalDate()))
        // On vacation too, and on an ordinary day never.
        assertTrue(prefs.isFree(Workday(at("10:00").toLocalDate(), WorkMode.ABSENT, note = "Ferie"), at("10:00").toLocalDate()))
        assertFalse(prefs.isFree(null, at("10:00").toLocalDate()))
    }

    @Test
    fun `turned off it never asks`() = assertNull(nextDrink(emptyList(), none, at("10:00"), AppSettings()))

    @Test
    fun `stops at the goal and in the evening`() {
        assertEquals(at("09:00", 25), nextDrink(glasses("09:00", "09:10", "09:20", "09:30", "09:40", "09:50"), none, at("10:00"), prefs))
        assertEquals(at("09:00", 25), nextDrink(glasses("17:30"), none, at("17:31"), prefs))
    }

    @Test
    fun `a glass still due is not asked for in the evening`() {
        assertEquals(at("12:40"), nextDrink(glasses("11:00"), none, at("18:59"), prefs))
        assertEquals(at("09:00", 25), nextDrink(glasses("11:00"), none, at("19:00"), prefs))
        assertEquals(NextGlass.Tomorrow, nextGlass(glasses("11:00"), none, at("23:59"), AppSettings()))
    }

    @Test
    fun `whoever ignores it is asked again only after a whole interval`() {
        assertEquals(at("10:40"), nextDrink(emptyList(), WaterReminder(asked = at("09:00")), at("09:25"), prefs))
        // Yesterday's does not count.
        assertEquals(at("09:00"), nextDrink(emptyList(), WaterReminder(asked = at("18:50", 23)), at("08:00"), prefs))
    }

    @Test
    fun `whoever is ahead waits longer, whoever is behind does not catch up`() {
        // Three left between 9:20 and 19:00, evenly.
        assertEquals(at("11:45"), nextDrink(glasses("09:00", "09:10", "09:20"), none, at("09:21"), prefs))
        assertEquals(at("16:40"), nextDrink(glasses("15:00"), none, at("15:01"), prefs))
    }

    @Test
    fun `says when the next glass is`() {
        val off = AppSettings()
        assertEquals(NextGlass.At(at("11:10")), nextGlass(glasses("09:30"), none, at("09:31"), off))
        assertEquals(NextGlass.Now, nextGlass(glasses("09:30"), none, at("11:10"), off))
        assertEquals(NextGlass.Tomorrow, nextGlass(glasses("17:30"), none, at("17:31"), prefs))
        assertEquals(NextGlass.Done, nextGlass(glasses("09:00", "09:10", "09:20", "09:30", "09:40", "09:50"), none, at("10:00"), prefs))
        // While the mascot waits it is time to drink; once it gives up, the next one.
        val asked = WaterReminder(asked = at("09:00"))
        assertEquals(NextGlass.Now, nextGlass(emptyList(), asked, at("09:10"), prefs))
        assertEquals(NextGlass.At(at("10:40")), nextGlass(emptyList(), asked, at("09:25"), prefs))
    }

    @Test
    fun `every glass lowers the water, down to the goal`() = WATER_GOALS.forEach { goal ->
        val levels = (0..goal).map { coolerLevel(it, goal) }
        assertEquals(levels.distinct().sorted(), levels)
        assertEquals(0 to COOLER_LEVELS - 1, levels.first() to levels.last())
        assertEquals(levels.last(), coolerLevel(goal + 3, goal))
    }

    @Test
    fun `later means later, unless one drinks in the meantime`() {
        val later = WaterReminder(asked = at("09:00"), snoozedUntil = at("09:35"))
        assertEquals(at("09:35"), nextDrink(emptyList(), later, at("09:05"), prefs))
        assertEquals(at("10:50"), nextDrink(glasses("09:10"), later, at("09:11"), prefs))
    }

    @Test
    fun `waits next to the cooler for a while`() {
        val asked = WaterReminder(asked = at("09:00"))
        assertTrue(asked.isWaiting(emptyList(), at("09:19")))
        assertFalse(asked.isWaiting(emptyList(), at("09:20")))
        assertFalse(asked.isWaiting(glasses("09:05"), at("09:06")))
        assertFalse(asked.copy(snoozedUntil = at("09:35")).isWaiting(emptyList(), at("09:06")))
    }

    @Test
    fun `a glass is a share of a nugget, up to one per day`() {
        assertEquals(NUGGET_PARTS / 2, waterParts(glasses("09:00", "10:00", "11:00")))
        assertEquals(NUGGET_PARTS, waterParts(List(9) { Glass(at("10:00"), 6) }))
        // Half a day and half another make a whole one, whatever the goal was.
        val yesterday = List(2) { Glass(at("10:00", 23), 4) }
        val mine = mine(emptyList(), at("12:00").toLocalDate(), yesterday + glasses("09:00", "10:00", "11:00", "11:30"))
        assertEquals(1, mine.nuggets)
        assertEquals(NUGGET_PARTS / 6, mine.parts)
        assertFalse(mine.today)
    }

    @Test
    fun `every goal divides a nugget evenly`() = WATER_GOALS.forEach { assertEquals(0, NUGGET_PARTS % it) }
}
