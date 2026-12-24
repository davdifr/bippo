package app.badgecheck.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BreakTest {
    /** Every step until it stands still. */
    private fun Trip.steps(): List<BreakStep> = generateSequence(this) { it.next().takeIf { _ -> it.ahead.isNotEmpty() } }.map { it.step }.toList()

    @Test
    fun `goes towards the break room and comes back the other way`() {
        val out = listOf(BreakStep.LEAVING, BreakStep.ARRIVING)
        val back = listOf(BreakStep.GOING_BACK, BreakStep.COMING_BACK)
        assertTrue(out.all { it.towardsRight(Side.RIGHT) } && back.none { it.towardsRight(Side.RIGHT) })
        assertTrue(out.none { it.towardsRight(Side.LEFT) } && back.all { it.towardsRight(Side.LEFT) })
    }

    @Test
    fun `someone is in the break room from coming in to going out`() {
        val inside = listOf(BreakStep.ARRIVING, BreakStep.WAITING, BreakStep.DRINKING, BreakStep.CHEERING, BreakStep.GOING_BACK)
        assertEquals(inside, BreakStep.entries.filter { Break(it, Side.LEFT).inBreakRoom })
        // Without the widget it drinks at its desk.
        assertTrue(!Break(BreakStep.DRINKING).inBreakRoom)
    }

    @Test
    fun `the water stays up until the mascot has drunk`() {
        val trips = generateSequence(Trip().drink()) { it.next() }.take(8)
        val kept = trips.runningFold(Break(breakRoom = Side.RIGHT, glassesBefore = 2)) { state, trip -> state.at(trip) }.drop(1)
        val before = listOf(BreakStep.OFFICE, BreakStep.LEAVING, BreakStep.ARRIVING, BreakStep.DRINKING)
        assertEquals(before, kept.filter { it.glassesBefore == 2 }.map { it.step }.toList())
    }

    @Test
    fun `only stands still at the desk and next to the cooler`() = Side.entries.forEach { side ->
        BreakStep.entries.forEach { assertEquals(it.isStill, it.seconds(side) == null) }
    }

    @Test
    fun `waits when called, and drinks on the way without waiting`() {
        val called = Trip().call()
        assertEquals(BreakStep.WAITING, called.steps().last())
        val drunk = called.next().drink().steps()
        assertTrue(BreakStep.WAITING !in drunk && BreakStep.DRINKING in drunk)
        assertEquals(BreakStep.OFFICE, drunk.last())
    }

    @Test
    fun `whoever gives up goes back without drinking`() {
        val back = Trip(BreakStep.WAITING).giveUp().steps()
        assertTrue(BreakStep.DRINKING !in back)
        assertEquals(BreakStep.OFFICE, back.last())
        assertEquals(Trip(), Trip().giveUp())
    }

    @Test
    fun `a second glass or call does not start another trip`() {
        val drinking = Trip().drink().next()
        assertEquals(drinking, drinking.drink())
        val called = Trip().call()
        assertEquals(called, called.call())
    }

    @Test
    fun `called on the way back it reaches its desk, then sets off again`() {
        val steps = Trip(BreakStep.GOING_BACK, listOf(BreakStep.COMING_BACK, BreakStep.OFFICE)).call().steps()
        assertEquals(listOf(BreakStep.GOING_BACK, BreakStep.COMING_BACK, BreakStep.OFFICE, BreakStep.LEAVING, BreakStep.ARRIVING, BreakStep.WAITING), steps)
    }
}
