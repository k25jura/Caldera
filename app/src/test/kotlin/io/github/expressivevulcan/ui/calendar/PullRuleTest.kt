package io.github.expressivevulcan.ui.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PullRuleTest {

    private val stop = 56f

    @Test
    fun `resistance never passes the stop`() {
        assertEquals(0f, resisted(0f, stop), 0f)
        listOf(10f, 56f, 200f, 400f).forEach { assertTrue(resisted(it, stop) < stop) }
        assertTrue(resisted(10_000f, stop) <= stop)
    }

    @Test
    fun `resistance grows smoothly`() {
        val steps = (0..400 step 10).map { resisted(it.toFloat(), stop) }
        assertTrue(steps.zipWithNext().all { (a, b) -> b > a })
    }

    @Test
    fun `small pulls move almost one to one`() = assertTrue(resisted(4f, stop) > 3.5f)

    @Test
    fun `a pull upwards does not move the sheet`() = assertEquals(0f, resisted(-30f, stop), 0f)

    @Test
    fun `release near the stop opens`() = assertTrue(releaseOpens(stop * 0.9f, stop))

    @Test
    fun `early release closes`() = assertFalse(releaseOpens(stop * 0.5f, stop))

    @Test
    fun `overshoot is capped`() {
        val max = 24f
        assertTrue(cappedOvershoot(48f, max) < max)
        assertTrue(cappedOvershoot(1_000f, max) <= max)
        assertTrue(cappedOvershoot(2f, max) > 1.9f)
        assertEquals(0f, cappedOvershoot(0f, max), 0f)
        assertEquals(-5f, cappedOvershoot(-5f, max), 0f)
    }
}
