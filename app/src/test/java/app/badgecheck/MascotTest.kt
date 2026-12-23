package app.badgecheck

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import app.badgecheck.widget.MASCOT_HEIGHT
import app.badgecheck.widget.MASCOT_WIDTH
import app.badgecheck.widget.WidgetFormats
import app.badgecheck.widget.crispSize
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MascotTest {
    @Test
    fun `each artwork pixel takes a whole number of screen pixels`() {
        for (density in listOf(1.5f, 2f, 2.625f, 2.8125f, 3f, 3.5f)) {
            for (height in listOf(30, 36, 44, 56, 76)) {
                val (wideSky, high) = crispSize(height.dp, density)
                val multiplier = high.value * density / MASCOT_HEIGHT
                assertEquals("$height dp a $density", multiplier.roundToInt().toFloat(), multiplier, 0.01f)
                assertEquals("$height dp a $density", MASCOT_WIDTH * multiplier, wideSky.value * density, 0.1f)
                assertEquals("$height dp a $density", height * density, high.value * density, MASCOT_HEIGHT / 2f + 0.1f)
            }
        }
    }

    @Test
    fun `the 2x2 and 4x2 always get the scene, never a stretched row`() {
        for (width in 145..900 step 5) for (height in 190..700 step 5) {
            val format = WidgetFormats.chosen(DpSize(width.dp, height.dp))
            assertTrue("$width×$height: $format", format.height >= WidgetFormats.SCENE_SMALL.height)
        }
        assertEquals(WidgetFormats.SCENE_ROOMY, WidgetFormats.chosen(DpSize(226.dp, 234.dp)))
        assertEquals(WidgetFormats.ROW_WIDE, WidgetFormats.chosen(DpSize(496.dp, 101.dp)))
        assertTrue(WidgetFormats.all.size <= 16)
    }
}
