package app.badgecheck.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FestivityTest {
    private fun on(year: Int, month: Int, day: Int) = festivity(LocalDate.of(year, month, day))

    @Test
    fun `Christmas from its eve to Saint Stephen's`() {
        assertNull(on(2026, 12, 23))
        (24..26).forEach { assertEquals(Festivity.CHRISTMAS, on(2026, 12, it)) }
        assertNull(on(2026, 12, 27))
    }

    @Test
    fun `the new year from the night before`() {
        assertEquals(Festivity.NEW_YEAR, on(2026, 12, 31))
        assertEquals(Festivity.NEW_YEAR, on(2027, 1, 1))
        assertNull(on(2027, 1, 2))
    }

    @Test
    fun `not every holiday is one for the sky`() {
        assertNull(on(2027, 3, 28))
        assertNull(on(2026, 8, 15))
    }
}
