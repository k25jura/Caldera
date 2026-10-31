package io.github.expressivevulcan.ui.components

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Test

class MenuPositionTest {

    private val page = IntSize(400, 800)
    private val menu = IntSize(200, 300)

    private fun position(anchor: IntRect, size: IntSize = menu) = menuPosition(anchor, size, page, gap = 6, margin = 14)

    @Test
    fun `opens below and right-aligned to its anchor`() {
        assertEquals(IntOffset(180, 156), position(IntRect(300, 100, 380, 150)))
    }

    @Test
    fun `opens upwards when there is no room below`() {
        assertEquals(IntOffset(180, 394), position(IntRect(300, 700, 380, 750)))
    }

    @Test
    fun `stays inside the left margin when it is wider than the space`() {
        assertEquals(14, position(IntRect(20, 100, 100, 150)).x)
    }

    @Test
    fun `stays inside the right margin when its anchor runs past it`() {
        assertEquals(186, position(IntRect(320, 100, 400, 150)).x)
    }

    @Test
    fun `stays inside the top margin when it fits neither way`() {
        assertEquals(14, position(IntRect(300, 300, 380, 350), IntSize(200, 600)).y)
    }
}
