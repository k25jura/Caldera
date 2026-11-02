package io.github.expressivevulcan.ui.settings

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.chrisbanes.haze.rememberHazeState
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.NOTIFICATION_INTERVALS
import io.github.expressivevulcan.data.NotificationSettings
import io.github.expressivevulcan.data.ThemeMode
import io.github.expressivevulcan.ui.components.PageScaffold
import io.github.expressivevulcan.ui.theme.ExpressiveVulcanTheme
import org.junit.Assert.assertEquals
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

    /** [allowMaster] stands in for Android's permission answer to turning the master switch on. */
    private fun show(initial: NotificationSettings = NotificationSettings(), allowMaster: Boolean = true) {
        settings = initial
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                PageScaffold(rememberHazeState()) {
                    LazyColumn {
                        notificationSection(
                            settings = settings,
                            accessGranted = false,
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

    @Test
    fun offByDefault() {
        show()

        text(R.string.notify_master).assertIsOff()
        text(R.string.notify_watch).assertIsOff()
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

        text(R.string.notify_dismiss).assertIsNotEnabled()
        text(R.string.notify_watch).performClick()
        text(R.string.notify_dismiss).assertIsEnabled()
        text(R.string.notify_dismiss).performClick()
        text(R.string.notify_dismiss).assertIsOn()
        text(R.string.notify_watch).performClick()
        text(R.string.notify_dismiss).assertIsNotEnabled()
        text(R.string.notify_dismiss).assertIsOff()
    }

    @Test
    fun watchingIsIndependentOfTheMasterSwitch() {
        show()

        text(R.string.notify_watch).performClick()

        text(R.string.notify_watch).assertIsOn()
        text(R.string.notify_master).assertIsOff()
    }

    @Test
    fun intervalsOffered() {
        assertEquals(listOf(15, 30, 60), NOTIFICATION_INTERVALS)
        show()

        compose.onNodeWithText(context.getString(R.string.notify_interval_minutes, 60)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.notify_interval_minutes, 60)).performClick()
        NOTIFICATION_INTERVALS.forEach { minutes ->
            compose.onNodeWithText(context.getString(R.string.notify_interval_minutes, minutes)).assertExists()
        }
        compose.onNodeWithText(context.getString(R.string.notify_interval_minutes, 45)).assertDoesNotExist()
    }

    @Test
    fun accessRowOpensAndroidsPage() {
        show()

        text(R.string.notify_access).performClick()

        assertEquals(1, accessOpened)
        text(R.string.notify_access_missing).assertIsDisplayed()
    }
}
