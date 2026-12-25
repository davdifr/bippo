package app.badgecheck.ui

import app.badgecheck.domain.Decoration
import app.badgecheck.domain.Festivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CornerTest {
    private val all = Decoration.entries.toSet()

    /** Every set of things that can be on show, the empty one included. */
    private val sets = (0 until (1 shl all.size)).map { bits -> all.filterIndexed { n, _ -> bits shr n and 1 == 1 }.toSet() }

    /** The columns something takes, and the rows above the ground. */
    private fun Spot.columns(art: PixelArt) = x until x + art.width
    private fun Spot.rows(art: PixelArt) = lift until lift + art.height

    @Test fun `everything on show has a place, and only that`() {
        // All but the rug, which lies under the mascot and takes no room in the corner.
        for (things in sets) for (snug in listOf(false, true)) assertEquals(things - Decoration.RUG, corner(things, snug).places.keys)
    }

    @Test fun `the butterfly flies over the plant, or over the grass where the plant would be`() {
        val butterfly = Decoration.BUTTERFLY.art
        val plant = Decoration.PLANT.art
        assertEquals(plant.width, butterfly.width)
        for (things in sets.filter { Decoration.BUTTERFLY in it }) for (snug in listOf(false, true)) {
            val corner = corner(things, snug)
            val spot = corner.places.getValue(Decoration.BUTTERFLY)
            // With it or without, the corner is as wide as with the plant.
            assertEquals("$things", corner(things + Decoration.PLANT, snug).width, corner.width)
            assertEquals(-corner.width, spot.x)
            if (Decoration.PLANT in things) {
                assertEquals(corner.places.getValue(Decoration.PLANT).x, spot.x)
                assertEquals(plant.height + 1, spot.lift)
            } else {
                assertTrue(spot.lift > 0)
            }
            // Never so high that it ends up behind the clock of the status bar: the sky is 17 rows.
            assertTrue(spot.lift + butterfly.height <= 14)
        }
        // On a feast day with no room, it flies over what took the plant's place.
        val tree = Festivity.CHRISTMAS.things.first()
        val festive = corner(all, snug = true, guest = tree, instead = true)
        assertEquals(festive.guest!!.x to tree.height + 1, festive.places.getValue(Decoration.BUTTERFLY).run { x to lift })
    }

    @Test fun `nothing stands on something else, nor on the mascot`() {
        for (things in sets) for (snug in listOf(false, true)) {
            val corner = corner(things, snug)
            val boxes = corner.places.map { (thing, spot) -> spot.columns(thing.art) to spot.rows(thing.art) } +
                listOfNotNull(corner.table?.let { it.spot.columns(it.art) to it.spot.rows(it.art) })
            boxes.forEachIndexed { n, (columns, rows) ->
                assertTrue("$things", columns.last < 0)
                boxes.drop(n + 1).forEach { (others, theirs) ->
                    assertFalse("$things", columns.intersect(others).isNotEmpty() && rows.intersect(theirs).isNotEmpty())
                }
            }
        }
    }

    @Test fun `the table is there only for what needs it, and holds it all`() {
        for (things in sets) {
            val corner = corner(things)
            val onTop = things.filter { it == Decoration.LAVA_LAMP || it == Decoration.FISHBOWL }
            val table = corner.table
            if (onTop.isEmpty()) {
                assertNull("$things", table)
                continue
            }
            checkNotNull(table)
            assertEquals(0, table.spot.lift)
            for (thing in onTop) {
                val spot = corner.places.getValue(thing)
                assertEquals("$thing", table.art.height, spot.lift)
                assertTrue("$thing", spot.columns(thing.art).all { it in table.spot.columns(table.art) })
            }
            // No wider than it takes: at most a pixel of wood on either side.
            assertTrue("$things", table.art.width <= onTop.sumOf { it.art.width } + onTop.size + 1)
        }
    }

    @Test fun `the rest stands on the ground, the lamp nearest and the plant furthest`() {
        val corner = corner(all)
        assertEquals(0, corner.places.getValue(Decoration.LAMP).lift)
        assertEquals(0, corner.places.getValue(Decoration.PLANT).lift)
        assertEquals(corner.places.getValue(Decoration.LAMP).x, corner.places.values.maxOf { it.x })
        assertEquals(corner.places.getValue(Decoration.PLANT).x, corner.places.values.minOf { it.x })
        assertEquals(-corner.places.getValue(Decoration.PLANT).x, corner.width)
    }

    @Test fun `buying or putting away one thing never swaps the others`() {
        for (things in sets) {
            val order = corner(things).places.entries.sortedBy { it.value.x }.map { it.key }
            assertEquals("$things", corner(all).places.entries.sortedBy { it.value.x }.map { it.key }.filter { it in things }, order)
        }
    }

    @Test fun `with nothing on show it takes no room`() {
        assertEquals(0, corner(emptySet()).width)
        assertEquals(0, corner(emptySet(), snug = true).width)
    }

    @Test fun `snug it is narrower, with everything in the same order`() {
        assertEquals(corner(all).width - 1, corner(all, snug = true).width)
        for (things in sets) assertTrue("$things", corner(things, snug = true).width <= corner(things).width)
    }

    @Test fun `everything fits a 360 dp screen, beside the moon`() {
        // 60 columns: two of margin, the moon, the corner, the mascot, one of margin.
        assertTrue(2 + 11 + corner(all, snug = true).width + 19 + 1 <= 60)
    }

    @Test fun `what a feast day brings stands past everything else, a pixel away`() {
        val tree = Festivity.CHRISTMAS.things.first()
        for (things in sets) for (snug in listOf(false, true)) {
            val plain = corner(things, snug)
            val festive = corner(things, snug, guest = tree)
            assertEquals(plain.places, festive.places)
            val spot = festive.guest!!
            assertEquals(0, spot.lift)
            // A pixel from what comes before it, the mascot included; right beside the table where room is short.
            val gap = if (snug && Decoration.PLANT !in things && Decoration.BUTTERFLY !in things && plain.table != null) 0 else 1
            assertEquals("$things $snug", plain.width + gap + tree.width, festive.width)
            assertEquals(-festive.width, spot.x)
        }
        assertNull(corner(all).guest)
    }

    @Test fun `where not even that fits it takes the place of the plant`() {
        val tree = Festivity.CHRISTMAS.things.first()
        val instead = corner(all, snug = true, guest = tree, instead = true)
        assertFalse(Decoration.PLANT in instead.places)
        assertEquals(corner(all, snug = true).places[Decoration.PLANT], instead.guest)
        // As wide as the plant, so the corner is no wider than without it: it fits wherever that did.
        assertEquals(corner(all, snug = true).width, instead.width)
        Festivity.entries.flatMap { it.things }.forEach { assertTrue(it.width <= Decoration.PLANT.art.width) }
        // Without a guest there is nothing to make room for.
        assertEquals(corner(all, snug = true).places, corner(all, snug = true, instead = true).places)
    }
}
