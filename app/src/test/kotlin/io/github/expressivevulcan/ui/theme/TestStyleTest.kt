package io.github.expressivevulcan.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TestStyleTest {

    @Test
    fun `a quiz is found by its Polish name`() {
        assertEquals(TestKind.Quiz, TestKind.of("Kartkówka"))
    }

    @Test
    fun `a test is found whatever the case`() {
        assertEquals(TestKind.Test, TestKind.of("SPRAWDZIAN"))
    }

    @Test
    fun `class work is found inside a longer name`() {
        assertEquals(TestKind.ClassWork, TestKind.of("Praca klasowa"))
    }

    @Test
    fun `an unknown or empty type has no kind`() {
        assertNull(TestKind.of("Inne"))
        assertNull(TestKind.of(""))
    }
}
