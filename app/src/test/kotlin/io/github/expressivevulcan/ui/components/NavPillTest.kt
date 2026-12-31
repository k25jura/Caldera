package io.github.expressivevulcan.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NavPillTest {

    @Test
    fun `a tab is fully open when the indicator is on it`() {
        assertEquals(1f, tabCloseness(2f, 2), 0f)
    }

    @Test
    fun `a tab is closed one whole step away`() {
        assertEquals(0f, tabCloseness(3f, 2), 0f)
        assertEquals(0f, tabCloseness(0f, 2), 0f)
    }

    @Test
    fun `halfway is half open`() {
        assertEquals(0.5f, tabCloseness(2.5f, 2), 1e-6f)
    }

    @Test
    fun `a tab eases open rather than falling in a straight line`() {
        assertTrue(tabCloseness(2.25f, 2) > 0.75f)
    }

    @Test
    fun `a finger on the middle of the open tab is on that tab`() {
        // Four tabs, the open one 2.6 wide: 5.6 units across.
        assertEquals(0f, pillPosition(130f, 560f, 4), 1e-3f)
        assertEquals(3f, pillPosition(430f, 560f, 4), 1e-3f)
        assertEquals(1.5f, pillPosition(280f, 560f, 4), 1e-3f)
    }
}
