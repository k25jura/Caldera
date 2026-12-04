package io.github.expressivevulcan.notifications

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.ChangeItem
import io.github.expressivevulcan.data.ChangeKind
import io.github.expressivevulcan.data.ChangeRevision
import io.github.expressivevulcan.data.Changes
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.data.registry.StoredAccount
import io.github.expressivevulcan.ui.format.shortWeekdayDayMonth
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Reads the built notifications, so nothing reaches the shade and no permission is needed. */
@RunWith(AndroidJUnit4::class)
class NotifierTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val notifier = Notifier(context)
    private val account = StoredAccount(
        id = "account-a",
        pupilId = 1,
        unitId = 12,
        tenantUrl = "https://rest.example/powiat",
        loginId = null,
        pupilName = "Jan Kowalski",
        classDisplay = "3A",
        databaseName = "a.db",
        keyAlias = "key",
        isParent = null,
        picturePath = null,
        position = 0,
    )

    private fun Notification.text() = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()

    private fun Notification.title() = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()

    private fun build(titles: List<String>, showPupil: Boolean = false, kind: ChangeKind = ChangeKind.Grades) =
        notifier.build(account, Changes(kind, titles.map { ChangeItem(it) }), showPupil)

    @Before
    fun setUp() {
        check(context.packageName != "io.github.expressivevulcan") { "Refusing to run against the real package" }
    }

    @Test
    fun theTextIsPrivateAndThePublicVersionNamesOnlyTheCategory() {
        val notification = build(listOf("Matematyka"), showPupil = true)
        val public = checkNotNull(notification.publicVersion)

        assertEquals(Notification.VISIBILITY_PRIVATE, notification.visibility)
        assertEquals(context.getString(R.string.notify_grades), public.title())
        assertNull(public.text())
    }

    @Test
    fun eachKindHasItsOwnChannel() {
        val channels = ChangeKind.entries.map { build(listOf("x"), kind = it).channelId }

        assertEquals(ChangeKind.entries.size, channels.toSet().size)
    }

    @Test
    fun repeatedTitlesShowOnce() {
        assertEquals(context.getString(R.string.notify_folded_more, "Matematyka", 1), build(listOf("Matematyka", "Matematyka")).text())
    }

    @Test
    fun noTitlesStillGivesALine() {
        assertEquals(context.getString(R.string.notify_line_generic), build(emptyList()).text())
    }

    @Test
    fun thePupilIsNamedOnlyWhenAsked() {
        assertNull(build(listOf("Matematyka")).extras.getCharSequence(Notification.EXTRA_SUB_TEXT))
        assertEquals("Jan Kowalski", build(listOf("Matematyka"), showPupil = true).extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString())
        assertFalse(build(listOf("Matematyka"), showPupil = true).text().orEmpty().contains("Jan"))
    }

    @Test
    fun aSubstitutionReadsWhatWhenAndWho() {
        val day = LocalDate.of(2026, 11, 13)
        val item = ChangeItem("Język polski", date = day, position = 3, lessonStatus = LessonStatus.Substituted, teacher = "Anna Nowak", room = "3d")
        val head = listOf(
            context.getString(R.string.lesson_substituted),
            shortWeekdayDayMonth(day, context.resources.configuration.locales[0]),
            context.getString(R.string.notify_lesson, 3),
        ).joinToString(", ")

        val text = notifier.build(account, Changes(ChangeKind.Timetable, listOf(item)), showPupil = false).text()

        assertEquals(context.getString(R.string.notify_line_part, head, "Język polski, Anna Nowak (3d)"), text)
    }

    @Test
    fun aGradeLineHasItsMarkAndColumn() {
        val item = ChangeItem("Matematyka", detail = "5", note = "Sprawdzian")

        val text = notifier.build(account, Changes(ChangeKind.Grades, listOf(item)), showPupil = false).text()

        assertEquals(context.getString(R.string.notify_line_part, "Matematyka", "5") + " (Sprawdzian)", text)
    }

    @Test
    fun anEditedGradeUsesThePreviousAndCurrentMarks() {
        val item = ChangeItem("Matematyka", detail = "5", revision = ChangeRevision.Edited, previousDetail = "4")
        val notification = notifier.build(account, Changes(ChangeKind.Grades, listOf(item)), showPupil = false)
        val marks = context.getString(R.string.notify_grade_before_after, "4", "5")
        val line = context.getString(R.string.notify_line_part, "Matematyka", marks)

        assertEquals(context.getString(R.string.notify_grade_edited, line), notification.text())
        assertEquals(context.getString(R.string.notify_grade_changes), notification.extras.getString(Notification.EXTRA_TITLE))
    }

    @Test
    fun aWithdrawnChangeKeepsTheLessonAndDate() {
        val day = LocalDate.of(2026, 11, 13)
        val item = ChangeItem("Historia", date = day, position = 3, revision = ChangeRevision.Withdrawn)
        val notification = notifier.build(account, Changes(ChangeKind.Timetable, listOf(item)), showPupil = false)
        val head = listOf(
            context.getString(R.string.notify_timetable_withdrawn),
            shortWeekdayDayMonth(day, context.resources.configuration.locales[0]),
            context.getString(R.string.notify_lesson, 3),
        ).joinToString(", ")

        assertEquals(context.getString(R.string.notify_line_part, head, "Historia"), notification.text())
    }

    @Test
    fun severalChangesListOneLineEach() {
        val items = listOf(ChangeItem("Matematyka", detail = "5"), ChangeItem("Historia", detail = "4"))

        val notification = notifier.build(account, Changes(ChangeKind.Grades, items), showPupil = false)

        val firstLine = context.getString(R.string.notify_line_part, "Matematyka", "5")
        assertEquals(context.getString(R.string.notify_folded_more, firstLine, 1), notification.text())
        assertEquals(2, notification.extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.size)
    }

    @Test
    fun aTapHasSomewhereToGo() {
        assertNotNull(build(listOf("Matematyka")).contentIntent)
    }

    @Test
    fun aRevokedPermissionPostsNothing() {
        val blocked = Notifier(context, canPost = { false })

        blocked.post(account, Changes(ChangeKind.Grades, listOf(ChangeItem("Matematyka"))), showPupil = false)

        val manager = context.getSystemService(NotificationManager::class.java)
        assertTrue(manager.activeNotifications.none { it.tag == account.id })
    }
}
