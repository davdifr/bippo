package app.badgecheck.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FireworksTest {
    private val ground = 17

    private fun sparks(time: Int, columns: Int = 60): List<Pair<Int, Int>> = buildList { fireworks(time, columns, ground) { _, x, y -> add(x to y) } }

    @Test
    fun `between one show and the next the sky is as it was`() {
        assertTrue(sparks(-1).isEmpty())
        assertEquals(0f, fireworksDarkness(-1), 0f)
        fireworksGlow(-1) { _, _ -> throw AssertionError("no light without a show") }
    }

    @Test
    fun `nothing ever lands on the ground`() {
        for (columns in listOf(60, 69, 120)) for (time in 0..SHOW_END step 15) assertTrue("$time", sparks(time, columns).all { it.second < ground })
    }

    @Test
    fun `the lights go down first, and are back when the last spark is out`() {
        assertEquals(0f, fireworksDarkness(0), 0f)
        assertEquals(1f, fireworksDarkness(SHOW_END / 2), 0f)
        assertEquals(0f, fireworksDarkness(SHOW_END), 0f)
        val first = (0..SHOW_END).first { sparks(it).isNotEmpty() }
        val last = (0..SHOW_END).last { sparks(it).isNotEmpty() }
        // A rocket takes a little more than half a second to get up there: by then it is night.
        assertEquals(1f, fireworksDarkness(first + 550), 0f)
        assertTrue(fireworksDarkness(last) > 0.5f)
        assertTrue(sparks(SHOW_END).isEmpty())
    }

    @Test
    fun `the light of a burst never covers the scene`() {
        for (time in 0..SHOW_END step 10) {
            var total = 0f
            fireworksGlow(time) { _, strength -> assertTrue(strength in 0f..0.16f); total += strength }
            assertTrue("$time: $total", total < 0.6f)
        }
    }
}
