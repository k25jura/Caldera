package io.github.expressivevulcan.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class ShortNameTest {

    @Test
    fun `a name keeps its first word and the initial of its last`() {
        assertEquals("Jan K.", shortName(" Jan  Maria Kowalski "))
        assertEquals("Jan", shortName("Jan"))
        assertEquals("", shortName(""))
    }
}
