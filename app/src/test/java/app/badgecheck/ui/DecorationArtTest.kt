package app.badgecheck.ui

import app.badgecheck.domain.Decoration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DecorationArtTest {
    @Test fun `every frame has the size of the first, or it would jump`() {
        for (decoration in Decoration.entries) for (frame in decoration.frames) {
            assertEquals("$decoration", decoration.art.height, frame.art.height)
            assertTrue("$decoration", frame.art.rows.all { it.length == decoration.art.width })
            assertTrue("$decoration", frame.duration > 0)
        }
    }

    @Test fun `every pixel has a colour`() {
        for (decoration in Decoration.entries) for (frame in decoration.frames) {
            frame.art.rows.joinToString("").filter { it != '.' }.forEach { assertNotNull("$decoration $it", pixelColor(it, lit = false)) }
        }
    }

    @Test fun `the fish stays whole and behind the glass`() {
        val fish = Decoration.FISHBOWL.frames.map { frame -> frame.art.rows.sumOf { row -> row.count { it == 'o' || it == 'k' } } }
        assertEquals(setOf(14), fish.toSet())
        assertTrue(Decoration.FISHBOWL.frames.all { frame -> frame.art.rows.slice(3..6).all { it.first() == 'c' && it.last() == 'c' } })
    }
}
