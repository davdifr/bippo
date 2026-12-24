package app.badgecheck.domain

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class MascotLookTest {
    @Test
    fun `there are sixty classic mascots and thirty-six octopuses, all different`() {
        assertEquals(mapOf(MascotForm.CLASSIC to 60, MascotForm.OCTOPUS to 36), MascotLook.all.groupingBy { it.form }.eachCount())
        assertEquals(96, MascotLook.all.toSet().size)
        assertEquals(96, MascotLook.all.map { it.label }.toSet().size)
    }

    @Test
    fun `each shape and marking has its own place in the art`() {
        val versions = MascotLook.all.groupBy { it.version }.mapValues { (_, looks) -> looks.map { it.form to it.mark }.toSet() }
        assertEquals((0..9).toSet(), versions.keys)
        versions.values.forEach { assertEquals(1, it.size) }
        // The classic ones come first, where they have always been.
        MascotForm.CLASSIC.marks.forEach { assertEquals(it.ordinal, MascotLook(MascotColor.VIOLET, it).version) }
    }

    @Test
    fun `whoever already used the app keeps the original`() {
        repeat(200) { assertEquals(MascotLook.ORIGINAL, firstMascot(alreadyInUse = true, Random(it))) }
    }

    @Test
    fun `a new phone can get any of them`() {
        val random = Random(1)
        assertEquals(MascotLook.all.toSet(), List(2000) { firstMascot(alreadyInUse = false, random) }.toSet())
    }

    @Test
    fun `another one is never the same`() {
        val random = Random(1)
        for (look in MascotLook.all) repeat(100) { assertNotEquals(look, look.another(random)) }
    }
}
