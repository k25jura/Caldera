package io.github.expressivevulcan.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class RowShapesTest {

    @Test
    fun `a lone row is rounded all round`() {
        assertEquals(RowPosition.Only, rowPosition(0, 1))
    }

    @Test
    fun `rows in a group know where they sit`() {
        assertEquals(RowPosition.First, rowPosition(0, 3))
        assertEquals(RowPosition.Middle, rowPosition(1, 3))
        assertEquals(RowPosition.Last, rowPosition(2, 3))
    }

    @Test
    fun `a pair has no middle`() {
        assertEquals(RowPosition.First, rowPosition(0, 2))
        assertEquals(RowPosition.Last, rowPosition(1, 2))
    }
}
