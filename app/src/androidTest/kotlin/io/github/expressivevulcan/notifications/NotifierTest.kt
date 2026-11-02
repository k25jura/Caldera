package io.github.expressivevulcan.notifications

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.ChangeKind
import io.github.expressivevulcan.data.Changes
import io.github.expressivevulcan.data.registry.StoredAccount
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
        notifier.build(account, Changes(kind, titles), showPupil)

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
        assertEquals("Matematyka", build(listOf("Matematyka", "Matematyka")).text())
    }

    @Test
    fun noTitlesStillGivesALine() {
        assertEquals(context.getString(R.string.notify_line_generic), build(emptyList()).text())
    }

    @Test
    fun thePupilIsNamedOnlyWhenAsked() {
        assertFalse(build(listOf("Matematyka")).text().orEmpty().contains("Jan"))
        assertTrue(build(listOf("Matematyka"), showPupil = true).text().orEmpty().contains("Jan Kowalski"))
    }

    @Test
    fun aTapHasSomewhereToGo() {
        assertNotNull(build(listOf("Matematyka")).contentIntent)
    }

    @Test
    fun aRevokedPermissionPostsNothing() {
        val blocked = Notifier(context, canPost = { false })

        blocked.post(account, Changes(ChangeKind.Grades, listOf("Matematyka")), showPupil = false)

        val manager = context.getSystemService(NotificationManager::class.java)
        assertTrue(manager.activeNotifications.none { it.tag == account.id })
    }
}
