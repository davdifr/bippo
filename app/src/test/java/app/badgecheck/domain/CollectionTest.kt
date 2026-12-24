package app.badgecheck.domain

import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CollectionTest {
    @Test fun `buying spends nuggets, once`() {
        val bought = AppSettings().buy(Decoration.PLANT, mined = 12)
        assertEquals(setOf(Decoration.PLANT), bought.owned)
        assertEquals(2, bought.balance(12))
        assertEquals(bought, bought.buy(Decoration.PLANT, mined = 70))
    }

    @Test fun `without enough nuggets nothing happens`() {
        assertEquals(AppSettings(), AppSettings().buy(Decoration.PLANT, mined = 9))
        val bought = AppSettings().buy(Decoration.PLANT, mined = 34)
        assertEquals(bought, bought.buy(Decoration.LAMP, mined = 34))
        assertEquals(setOf(Decoration.PLANT, Decoration.LAMP), bought.buy(Decoration.LAMP, mined = 35).owned)
    }

    @Test fun `deleting days never goes below zero nor takes things back`() {
        val bought = AppSettings().buy(Decoration.PLANT, mined = 10)
        assertEquals(0, bought.balance(3))
        assertEquals(setOf(Decoration.PLANT), bought.displayed)
    }

    @Test fun `what is put away stays owned`() {
        val away = AppSettings(owned = setOf(Decoration.PLANT), hidden = setOf(Decoration.PLANT))
        assertTrue(away.displayed.isEmpty())
        assertEquals(1, away.balance(11))
    }

    @Test fun `a tap goes through every colour of the lava lamp and starts again`() {
        var color = AppSettings().lavaColor
        val seen = LavaColor.entries.map { color.also { color = color.next } }
        assertEquals(LavaColor.entries, seen)
        assertEquals(AppSettings().lavaColor, color)
    }

    @Test fun `the nugget of the day is noticed, even the very first`() {
        val monday = LocalDate.of(2026, 12, 14)
        val day = Workday(monday, WorkMode.OFFICE, LocalTime.of(8, 30), LocalTime.of(17, 15), Origin.CONFIRMED, Origin.CONFIRMED)
        assertEquals(Mine(1, today = true), mine(listOf(day), monday))
        assertFalse(mine(listOf(day), monday.plusDays(1)).today)
        assertFalse(mine(listOf(day.copy(clockOut = null, clockOutOrigin = null)), monday).today)
    }
}
