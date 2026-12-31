package io.github.expressivevulcan.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

class ListDetailStackTest {

    @Test
    fun `beside its list a page takes the place of the one open`() {
        val stack = mutableListOf("home", "mail", "a")
        stack.openBeside("mail", "b", wide = true)
        assertEquals(listOf("home", "mail", "b"), stack)
    }

    @Test
    fun `on its own a page opens once, however often it is tapped`() {
        val stack = mutableListOf("home", "mail")
        stack.openBeside("mail", "a", wide = false)
        stack.openBeside("mail", "b", wide = false)
        assertEquals(listOf("home", "mail", "a"), stack)
    }

    @Test
    fun `a tap from a list no longer on show opens nothing`() {
        val stack = mutableListOf("home", "mail", "a", "write")
        stack.openBeside("mail", "b", wide = true)
        assertEquals(listOf("home", "mail", "a", "write"), stack)
    }

    @Test
    fun `closing a list closes what is beside it`() {
        val stack = mutableListOf("home", "mail", "a")
        stack.closeList("mail")
        assertEquals(listOf("home"), stack)
        stack.closeList("home")
        assertEquals(listOf("home"), stack)
    }
}
