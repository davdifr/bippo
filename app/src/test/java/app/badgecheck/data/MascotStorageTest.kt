package app.badgecheck.data

import app.badgecheck.domain.MascotColor
import app.badgecheck.domain.MascotLook
import app.badgecheck.domain.MascotMark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MascotStorageTest {
    @Test
    fun `every mascot is read back as it was saved`() {
        for (look in MascotLook.all) assertEquals(look, mascot(look.stored))
    }

    @Test
    fun `those saved before the octopus came stay the same`() {
        assertEquals(MascotLook(MascotColor.TEAL, MascotMark.STRIPES), mascot("TEAL STRIPES"))
        assertEquals("TEAL STRIPES", MascotLook(MascotColor.TEAL, MascotMark.STRIPES).stored)
    }

    @Test
    fun `what this version does not know is not a mascot`() {
        for (stored in listOf("", "TEAL", "TEAL PLAIN SQUID", "TEAL STRIPES OCTOPUS", "APRICOT PLAIN OCTOPUS", "TEAL TIPS")) assertNull(stored, mascot(stored))
    }
}
