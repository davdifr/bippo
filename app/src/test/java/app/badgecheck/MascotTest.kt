package app.badgecheck

import androidx.compose.ui.unit.dp
import app.badgecheck.widget.MASCOT_HEIGHT
import app.badgecheck.widget.MASCOT_WIDTH
import app.badgecheck.widget.crispSize
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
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
}
