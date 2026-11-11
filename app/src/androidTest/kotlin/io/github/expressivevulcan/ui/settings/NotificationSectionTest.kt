package io.github.expressivevulcan.ui.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.chrisbanes.haze.rememberHazeState
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.NOTIFICATION_INTERVALS
import io.github.expressivevulcan.data.NotificationSettings
import io.github.expressivevulcan.data.ThemeMode
import io.github.expressivevulcan.ui.components.PageScaffold
import io.github.expressivevulcan.ui.components.ROW_ICON_TAG
import io.github.expressivevulcan.ui.theme.ExpressiveVulcanTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotificationSectionTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private var settings by mutableStateOf(NotificationSettings())
    private var refused by mutableStateOf(false)
    private var accessOpened = 0
    private var accessGranted = true

    /** [allowMaster] stands in for Android's permission answer to turning the master switch on. */
    private fun show(
        initial: NotificationSettings = NotificationSettings(),
        allowMaster: Boolean = true,
        access: Boolean = true,
    ) {
        settings = initial
        accessGranted = access
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                PageScaffold(rememberHazeState()) {
                    LazyColumn(Modifier.fillMaxSize()) {
                        notificationSection(
                            settings = settings,
                            accessGranted = accessGranted,
                            permissionRefused = refused,
                            onMasterChange = { on ->
                                if (on && !allowMaster) {
                                    refused = true
                                } else {
                                    refused = false
                                    settings = settings.copy(enabled = on)
                                }
                            },
                            onChange = { settings = it(settings) },
                            onOpenAccess = { accessOpened++ },
                        )
                    }
                }
            }
        }
    }

    private fun text(id: Int) = compose.onNodeWithText(context.getString(id))

    /** The list is lazy, so a row below the fold is scrolled to before it is used. */
    private fun row(id: Int) = text(id).also {
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(context.getString(id)))
    }

    @Test
    fun offByDefault() {
        show()

        text(R.string.notify_master).assertIsOff()
        row(R.string.notify_watch).assertIsOff()
        text(R.string.notify_grades).assertIsOn()
        text(R.string.notify_tests).assertIsOn()
        text(R.string.notify_absences).assertIsOn()
        text(R.string.notify_timetable).assertIsOn()
    }

    @Test
    fun refusedPermissionStaysOff() {
        show(allowMaster = false)

        text(R.string.notify_master).performClick()

        text(R.string.notify_master).assertIsOff()
        text(R.string.notify_permission_refused).assertIsDisplayed()
    }

    @Test
    fun grantedPermissionTurnsItOn() {
        show()

        text(R.string.notify_master).performClick()

        text(R.string.notify_master).assertIsOn()
        text(R.string.notify_permission_refused).assertDoesNotExist()
    }

    @Test
    fun dismissNeedsWatch() {
        show()

        row(R.string.notify_dismiss).assertIsNotEnabled()
        row(R.string.notify_watch).performClick()
        row(R.string.notify_dismiss).assertIsEnabled()
        row(R.string.notify_dismiss).performClick()
        row(R.string.notify_dismiss).assertIsOn()
        row(R.string.notify_watch).performClick()
        row(R.string.notify_dismiss).assertIsNotEnabled()
        row(R.string.notify_dismiss).assertIsOff()
    }

    @Test
    fun watchingIsIndependentOfTheMasterSwitch() {
        show()

        row(R.string.notify_watch).performClick()

        row(R.string.notify_watch).assertIsOn()
        text(R.string.notify_master).assertIsOff()
    }

    @Test
    fun intervalsOffered() {
        assertEquals(listOf(15, 30, 60), NOTIFICATION_INTERVALS)
        show(NotificationSettings(enabled = true))

        fun minutes(value: Int) = compose.onAllNodesWithText(context.getString(R.string.notify_interval_minutes, value))
        minutes(60).assertCountEquals(1)
        minutes(15).assertCountEquals(0)

        // Tapping the row opens the menu, like the other dropdown tests; the chosen value shows in the pill too.
        text(R.string.notify_interval).performClick()

        minutes(15).assertCountEquals(1)
        minutes(30).assertCountEquals(1)
        minutes(60).assertCountEquals(2)
        minutes(45).assertCountEquals(0)
    }

    @Test
    fun intervalAndCategoriesAreDisabledWhileOff() {
        show()

        text(R.string.notify_interval).assertIsNotEnabled()
        listOf(R.string.notify_grades, R.string.notify_tests, R.string.notify_absences, R.string.notify_timetable)
            .forEach { text(it).assertIsNotEnabled() }
        text(R.string.notify_master).assertIsEnabled()

        text(R.string.notify_master).performClick()

        text(R.string.notify_interval).assertIsEnabled()
        text(R.string.notify_grades).assertIsEnabled()
    }

    @Test
    fun categoriesSitInTheirOwnGroup() {
        show()

        fun top(id: Int) = text(id).getUnclippedBoundsInRoot().top
        fun bottom(id: Int) = text(id).getUnclippedBoundsInRoot().bottom
        val inGroup = top(R.string.notify_tests) - bottom(R.string.notify_grades)
        assertEquals(inGroup, top(R.string.notify_absences) - bottom(R.string.notify_tests))
        assertEquals(inGroup, top(R.string.notify_timetable) - bottom(R.string.notify_absences))
        // The label and the page's spacing push the categories away from the rows above them.
        text(R.string.notify_what).assertIsDisplayed()
        assertTrue(top(R.string.notify_grades) - bottom(R.string.notify_interval) > inGroup)
        assertTrue(top(R.string.notify_what) >= bottom(R.string.notify_interval))
        assertTrue(top(R.string.notify_grades) >= text(R.string.notify_what).getUnclippedBoundsInRoot().bottom)
    }

    @Test
    fun watchWithoutAccessOpensTheAccessPage() {
        show(access = false)

        row(R.string.notify_watch).performClick()

        assertEquals(1, accessOpened)
        assertFalse(settings.watchVulcan)
        row(R.string.notify_watch).assertIsOff()
        row(R.string.notify_dismiss).assertIsNotEnabled()
    }

    @Test
    fun storedWatchingShowsOffWithoutAccess() {
        show(NotificationSettings(watchVulcan = true), access = false)

        row(R.string.notify_watch).assertIsOff()
        row(R.string.notify_dismiss).assertIsNotEnabled()
    }

    @Test
    fun rowsHaveIcons() {
        show()

        // The bell, the clock and the four categories.
        compose.onAllNodesWithTag(ROW_ICON_TAG, useUnmergedTree = true).assertCountEquals(6)
    }

    @Test
    fun accessRowOpensAndroidsPage() {
        show(access = false)

        row(R.string.notify_access).performClick()

        assertEquals(1, accessOpened)
        row(R.string.notify_access_missing).assertIsDisplayed()
    }
}
