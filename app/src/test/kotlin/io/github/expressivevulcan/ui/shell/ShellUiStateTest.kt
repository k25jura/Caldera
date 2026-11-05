package io.github.expressivevulcan.ui.shell

import io.github.expressivevulcan.data.db.SyncDomain
import io.github.expressivevulcan.data.db.SyncFailure
import io.github.expressivevulcan.data.db.SyncStatusEntity
import io.github.expressivevulcan.data.registry.StoredAccount
import io.github.expressivevulcan.ui.account
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class ShellUiStateTest {

    private fun status(domain: SyncDomain, at: String?, failure: SyncFailure? = null) =
        SyncStatusEntity(domain, at?.let(Instant::parse), failure, null)

    private fun state(statuses: List<SyncStatusEntity> = emptyList(), name: String = "Jan Kowalski") =
        shellUiState(account(name), statuses, isSyncing = false)

    @Test
    fun `initials come from the first and last names`() {
        assertEquals("JP", state(name = "Jan Przykładowy").initials)
        assertEquals("JK", state(name = "Jan Marek Kowalski").initials)
    }

    @Test
    fun `initials keep polish letters`() {
        assertEquals("ŁŻ", state(name = "Łukasz Żak").initials)
    }

    @Test
    fun `one name gives one initial`() {
        assertEquals("J", state(name = "Jan").initials)
    }

    @Test
    fun `a blank name gives a question mark`() {
        assertEquals("?", state(name = "  ").initials)
    }

    @Test
    fun `subtitle joins what is known`() {
        assertEquals("3A · SP 1", state().subtitle)
        assertNull(shellUiState(account().copy(classDisplay = null, schoolName = null), emptyList(), false).subtitle)
    }

    @Test
    fun `schoolInfoFailureRaisesNoWarning`() {
        val state = state(
            listOf(
                status(SyncDomain.Grades, "2026-11-02T08:00:00Z"),
                status(SyncDomain.SchoolInfo, null, SyncFailure.Network),
            ),
        )

        assertNull(state.failure)
        assertEquals(Instant.parse("2026-11-02T08:00:00Z"), state.lastSyncedAt)
    }

    @Test
    fun `teachersFailureRaisesNoWarning`() {
        val state = state(
            listOf(
                status(SyncDomain.Grades, "2026-11-02T08:00:00Z"),
                status(SyncDomain.Teachers, null, SyncFailure.Network),
            ),
        )

        assertNull(state.failure)
        assertEquals(Instant.parse("2026-11-02T08:00:00Z"), state.lastSyncedAt)
    }

    private fun school(account: io.github.expressivevulcan.data.db.AccountEntity, hasInfo: Boolean = false) =
        shellUiState(account, emptyList(), false, hasSchoolInfo = hasInfo).school

    @Test
    fun `constituentNameIsPreferred`() {
        val details = school(account().copy(constituentName = "Zespol Szkol nr 2", schoolName = "SP 1"))

        assertEquals("Zespol Szkol nr 2", details.name)
    }

    @Test
    fun `fallsBackToSchoolName`() {
        assertEquals("SP 1", school(account()).name)
        assertEquals("SP 1", school(account().copy(constituentName = " ")).name)
    }

    @Test
    fun `address prefers the constituent's`() {
        val both = account().copy(constituentAddress = "ul. A 1", schoolAddress = "ul. B 2")

        assertEquals("ul. A 1", school(both).address)
        assertEquals("ul. B 2", school(both.copy(constituentAddress = null)).address)
        assertNull(school(account()).address)
    }

    @Test
    fun `patron comes from either source`() {
        assertEquals("SP im. Jan Paweł II", school(account().copy(schoolName = "SP", schoolPatron = "Jan Paweł II")).nameWithPatron)
        assertEquals("SP im. Maria", school(account().copy(schoolName = "SP", constituentPatron = "Maria", schoolPatron = "Jan")).nameWithPatron)
        assertEquals("SP 1", school(account()).nameWithPatron)
    }

    @Test
    fun `a patron the name already holds is not repeated`() {
        val named = account().copy(constituentName = "SP 1 im. Jana Pawła II", constituentPatron = "Jana Pawła II")

        assertEquals("SP 1 im. Jana Pawła II", school(named).nameWithPatron)
    }

    @Test
    fun `the name and patron read as one line`() {
        assertEquals("SP nr 5 im. Jana Pawła II", nameWithPatron("SP nr 5", "Jana Pawła II"))
    }

    @Test
    fun `a name that already holds the patron is unchanged`() {
        assertEquals("SP nr 5 im. Jana Pawła II", nameWithPatron("SP nr 5 im. Jana Pawła II", "jana pawła ii"))
    }

    @Test
    fun `a patron already starting with im is not given a second one`() {
        assertEquals("SP nr 5 im. Jana Pawła II", nameWithPatron("SP nr 5", "im. Jana Pawła II"))
    }

    @Test
    fun `no patron leaves the name`() {
        assertEquals("SP nr 5", nameWithPatron("SP nr 5", null))
        assertEquals("SP nr 5", nameWithPatron("SP nr 5", "  "))
        assertNull(nameWithPatron(null, "Jana Pawła II"))
    }

    @Test
    fun `the school details carry the joined name`() {
        val joined = school(account().copy(schoolName = "SP nr 5", schoolPatron = "Jana Pawła II"))

        assertEquals("SP nr 5 im. Jana Pawła II", joined.nameWithPatron)
    }

    @Test
    fun `infoRowFollowsTheRows`() {
        assertEquals(false, school(account()).hasInfo)
        assertEquals(true, school(account(), hasInfo = true).hasInfo)
    }

    private fun stored(id: String, name: String, isParent: Boolean?, picture: String? = null) =
        StoredAccount(id, 1, 1, "", null, name, "3A", "$id.db", "key-$id", isParent, picture, 0)

    private fun withRole(isParent: Boolean?, classDisplay: String? = "3A"): ShellUiState {
        val rows = listOf(stored("a", "Jan Kowalski", isParent))
        return shellUiState(account().copy(classDisplay = classDisplay), emptyList(), false, rows, "a")
    }

    private fun ShellUiState.line() = roleLine(pupil = "Pupil", parentOf = { "Parent of $it" })

    @Test
    fun `a pupil's role line names the role and the class`() {
        assertEquals("Pupil, 3A", withRole(isParent = false).line())
    }

    @Test
    fun `a parent's role line names the child and the class`() {
        assertEquals("Parent of Jan, 3A", withRole(isParent = true).line())
    }

    @Test
    fun `an unknown role leaves the role word out`() {
        assertEquals("3A", withRole(isParent = null).line())
        assertNull(withRole(isParent = null, classDisplay = null).line())
    }

    @Test
    fun `a known role without a class stands alone`() {
        assertEquals("Pupil", withRole(isParent = false, classDisplay = null).line())
    }

    @Test
    fun `the chips list every stored account with its initials and the active one`() {
        val rows = listOf(stored("a", "Jan Kowalski", false), stored("b", "Anna Nowak", true, "avatars/b.jpg"))

        val shell = shellUiState(account(), emptyList(), false, rows, "b")

        assertEquals(listOf("a", "b"), shell.accounts.map { it.id })
        assertEquals(listOf("JK", "AN"), shell.accounts.map { it.initials })
        assertEquals("avatars/b.jpg", shell.accounts[1].picturePath)
        assertEquals("b", shell.activeAccountId)
        assertEquals(true, shell.isParent)
    }

    @Test
    fun `sample data has no stored role`() {
        assertNull(state().isParent)
    }

    @Test
    fun `last synced reports the oldest domain so the label never overstates freshness`() {
        val state = state(
            listOf(
                status(SyncDomain.Grades, "2026-10-29T06:30:00Z"),
                status(SyncDomain.Timetable, "2026-10-29T05:00:00Z"),
                status(SyncDomain.Attendance, "2026-10-29T06:30:00Z"),
            ),
        )

        assertEquals(Instant.parse("2026-10-29T05:00:00Z"), state.lastSyncedAt)
    }

    @Test
    fun `a domain that never synced leaves last synced unknown`() {
        val state = state(listOf(status(SyncDomain.Grades, "2026-10-29T06:30:00Z"), status(SyncDomain.Timetable, null)))

        assertNull(state.lastSyncedAt)
    }

    @Test
    fun `the failure the pupil must act on outranks a passing network blip`() {
        val state = state(
            listOf(
                status(SyncDomain.Grades, null, SyncFailure.Network),
                status(SyncDomain.Timetable, null, SyncFailure.DeviceNotPaired),
            ),
        )

        assertEquals(SyncFailure.DeviceNotPaired, state.failure)
    }

    @Test
    fun `a failure in a domain with no screen shows no banner`() {
        val state = state(
            listOf(
                status(SyncDomain.Grades, "2026-10-29T06:30:00Z"),
                status(SyncDomain.DaysOff, null, SyncFailure.BadResponse),
            ),
        )

        assertNull(state.failure)
    }

    @Test
    fun `a failure in tests shows in the banner`() {
        val state = state(
            listOf(
                status(SyncDomain.Grades, "2026-10-29T06:30:00Z"),
                status(SyncDomain.Exams, null, SyncFailure.BadResponse),
            ),
        )

        assertEquals(SyncFailure.BadResponse, state.failure)
    }

    @Test
    fun `a domain that never synced does not hide the update time`() {
        val state = state(
            listOf(
                status(SyncDomain.Grades, "2026-10-29T06:30:00Z"),
                status(SyncDomain.Timetable, "2026-10-29T06:30:00Z"),
                status(SyncDomain.Attendance, "2026-10-29T06:30:00Z"),
                status(SyncDomain.DaysOff, null),
            ),
        )

        assertEquals(Instant.parse("2026-10-29T06:30:00Z"), state.lastSyncedAt)
    }
}
