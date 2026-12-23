package app.badgecheck.domain

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class MascotLookTest {
    @Test
    fun `there are sixty mascots, all different`() {
        assertEquals(60, MascotLook.all.toSet().size)
        assertEquals(60, MascotLook.all.map { it.label }.toSet().size)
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
