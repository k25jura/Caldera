package io.github.expressivevulcan.notifications

import io.github.expressivevulcan.data.ChangeKind
import io.github.expressivevulcan.ui.home.HomeTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotifierTextTest {

    @Test
    fun `a moved lesson's two titles show once`() {
        assertEquals("Matematyka, Historia", titlesLine(listOf("Matematyka", "Historia", "Matematyka")))
    }

    @Test
    fun `no titles give no line, so the caller uses the generic one`() {
        assertNull(titlesLine(emptyList()))
    }

    @Test
    fun `blank titles count as none`() {
        assertNull(titlesLine(listOf(" ", "")))
    }

    @Test
    fun `each kind opens its own tab`() {
        assertEquals(HomeTab.Grades, ChangeKind.Grades.homeTab())
        assertEquals(HomeTab.Tests, ChangeKind.Tests.homeTab())
        assertEquals(HomeTab.Attendance, ChangeKind.Absences.homeTab())
        assertEquals(HomeTab.Timetable, ChangeKind.Timetable.homeTab())
    }

    @Test
    fun `no account id is no request`() {
        assertNull(openRequest(null, "Grades"))
    }

    @Test
    fun `an unknown tab keeps the account and opens nothing`() {
        assertEquals(OpenRequest("a", null), openRequest("a", "Nonsense"))
    }

    @Test
    fun `extras become a request`() {
        assertEquals(OpenRequest("a", HomeTab.Tests), openRequest("a", "Tests"))
    }
}
