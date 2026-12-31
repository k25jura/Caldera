package io.github.expressivevulcan.notifications

import io.github.expressivevulcan.data.ChangeKind
import io.github.expressivevulcan.ui.home.HomeTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @Test
    fun `the summary goes when only the signed out account's notifications remain`() {
        val active = listOf<Pair<String?, Int>>("a" to 0, "a" to 2, null to Notifier.SUMMARY_ID)

        assertFalse(summaryHasChildren(active, except = "a"))
    }

    @Test
    fun `another account's notification keeps the summary`() {
        val active = listOf<Pair<String?, Int>>("a" to 0, "b" to 1, null to Notifier.SUMMARY_ID)

        assertTrue(summaryHasChildren(active, except = "a"))
    }

    @Test
    fun `a grades tap keeps its subject`() =
        assertEquals(OpenRequest("a", HomeTab.Grades, "Matematyka"), openRequest("a", "Grades", "Matematyka"))

    @Test
    fun `only the Grades tab opens a subject`() =
        assertEquals(OpenRequest("a", HomeTab.Tests), openRequest("a", "Tests", "Matematyka"))

    @Test
    fun `every kind's tap comes back as somewhere to go`() {
        ChangeKind.entries.forEach { kind ->
            val request = checkNotNull(openRequest("a", kind.destination()))
            assertEquals(kind.homeTab(), request.tab)
            assertEquals(kind == ChangeKind.SchoolInfo, request.schoolInfo)
            assertEquals(kind.takeIf { it.homeTab() == null && it != ChangeKind.SchoolInfo }, request.page)
        }
    }
}
