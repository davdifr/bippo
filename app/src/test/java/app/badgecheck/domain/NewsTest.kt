package app.badgecheck.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NewsTest {
    @Test
    fun `whoever updates is told what came after the version they had`() {
        assertEquals(listOf(40, 39), newsSince(BEFORE_NEWS).map { it.code })
        assertEquals(listOf(LATEST_NEWS), newsSince(39).map { it.code })
        assertTrue(newsSince(LATEST_NEWS).isEmpty())
        // Newest first, whatever was skipped.
        assertEquals(RELEASES.map { it.code }.sortedDescending(), newsSince(0).map { it.code })
    }

    @Test
    fun `a new user is told nothing`() = assertTrue(newsSince(null).isEmpty())

    @Test
    fun `the versions are in order, each with something short to say`() {
        assertEquals(RELEASES.map { it.code }.sorted().distinct(), RELEASES.map { it.code })
        assertTrue(RELEASES.all { it.code > BEFORE_NEWS && it.news.isNotEmpty() })
        assertTrue(RELEASES.flatMap { it.news }.all { it.length <= 80 && it.endsWith(".") })
    }
}
