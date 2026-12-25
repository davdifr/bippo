package app.badgecheck.ui

import app.badgecheck.domain.Decoration
import app.badgecheck.domain.LavaColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DecorationArtTest {
    @Test fun `every frame has the size of the first, or it would jump`() {
        for (decoration in Decoration.entries) for (frame in decoration.frames + decoration.frames(dark = true)) {
            assertEquals("$decoration", decoration.art.height, frame.art.height)
            assertTrue("$decoration", frame.art.rows.all { it.length == decoration.art.width })
            assertTrue("$decoration", frame.duration > 0)
        }
    }

    @Test fun `every pixel has a colour`() {
        for (decoration in Decoration.entries) for (frame in decoration.frames + decoration.frames(dark = true)) {
            frame.art.rows.joinToString("").filter { it != '.' }.forEach { assertNotNull("$decoration $it", pixelColor(it, lit = false)) }
        }
    }

    @Test fun `the lava lamp has a colour of its own for every one it can take`() {
        val wax = LavaColor.entries.map { pixelColor('W', lit = false, lava = it) }
        assertEquals(LavaColor.entries.size, wax.toSet().size)
        for (color in LavaColor.entries) {
            assertEquals(3, "Wqh".map { pixelColor(it, lit = false, lava = color) }.toSet().size)
        }
    }

    @Test fun `the wax never leaves the glass, and the lamp keeps its shape`() {
        val still = Decoration.LAVA_LAMP.art.rows
        for (frame in Decoration.LAVA_LAMP.frames) frame.art.rows.zip(still).forEach { (row, first) ->
            row.zip(first).forEach { (pixel, same) -> if (pixel != same) assertTrue("$row", pixel == 'W' && same in "qh") }
        }
    }

    @Test fun `the glow is around the lamp, never on it`() {
        val lamp = Decoration.LAVA_LAMP.art
        assertTrue(LAVA_GLOW.isNotEmpty())
        for ((x, y, strength) in LAVA_GLOW) {
            assertTrue(lamp.rows.getOrNull(y)?.getOrNull(x).let { it == null || it == '.' })
            assertTrue(strength > 0f && strength < 0.5f)
            // Not below its foot: there is the table.
            assertTrue(y < lamp.height)
        }
    }

    @Test fun `in the dark the butterfly is a firefly, and nothing else changes`() {
        for (decoration in Decoration.entries - Decoration.BUTTERFLY) assertEquals(decoration.frames, decoration.frames(dark = true))
        val firefly = Decoration.BUTTERFLY.frames(dark = true)
        // A single light, and now and then not even that.
        assertTrue(firefly.all { frame -> frame.art.rows.sumOf { row -> row.count { it != '.' } } <= 1 })
        assertTrue(firefly.any { frame -> frame.art.rows.all { row -> row.all { it == '.' } } })
        assertTrue(Decoration.BUTTERFLY.frames.all { frame -> frame.art.rows.any { 'k' in it } })
    }

    @Test fun `the rug is as wide as the mascot, and lies still`() {
        assertEquals(19 to 2, Decoration.RUG.art.width to Decoration.RUG.art.height)
        assertEquals(1, Decoration.RUG.frames.size)
    }

    @Test fun `the icons fit their row in the list`() {
        assertEquals(Decoration.entries.map { it.price }.sorted(), Decoration.entries.map { it.price })
        for (decoration in Decoration.entries) assertTrue("$decoration", decoration.icon.height <= 10 && decoration.icon.width <= 10)
    }

    @Test fun `the empty glass is the outline of the full one`() {
        GLASS_FULL.rows.joinToString("").filter { it != '.' }.forEach { assertNotNull("$it", pixelColor(it, lit = false)) }
        assertEquals(GLASS_FULL.rows.map { it.length }, GLASS_EMPTY.rows.map { it.length })
        GLASS_EMPTY.rows.zip(GLASS_FULL.rows).forEach { (empty, full) ->
            assertTrue(empty, empty.indices.all { empty[it] == '.' || empty[it] == full[it] })
            assertEquals(full.first() to full.last(), empty.first() to empty.last())
        }
    }

    @Test fun `the fish stays whole and behind the glass`() {
        val fish = Decoration.FISHBOWL.frames.map { frame -> frame.art.rows.sumOf { row -> row.count { it == 'o' || it == 'k' } } }
        assertEquals(setOf(14), fish.toSet())
        assertTrue(Decoration.FISHBOWL.frames.all { frame -> frame.art.rows.slice(3..6).all { it.first() == 'c' && it.last() == 'c' } })
    }
}
