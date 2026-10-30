package io.github.expressivevulcan.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

class BackStackTest {

    @Test
    fun `a double tap on back cannot empty the stack`() {
        val stack = mutableListOf("home", "account")

        stack.popIfNotRoot()
        stack.popIfNotRoot()

        assertEquals(listOf("home"), stack)
    }

    @Test
    fun `a double tap on a row pushes the page once`() {
        val stack = mutableListOf("home")

        stack.pushIfNew("account")
        stack.pushIfNew("account")

        assertEquals(listOf("home", "account"), stack)
    }

    @Test
    fun `the same page can be pushed again after leaving it`() {
        val stack = mutableListOf("home", "account")

        stack.popIfNotRoot()
        stack.pushIfNew("account")

        assertEquals(listOf("home", "account"), stack)
    }
}
