package io.github.expressivevulcan.ui.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.chrisbanes.haze.rememberHazeState
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.AppSettings
import io.github.expressivevulcan.data.NOTIFICATION_INTERVALS
import io.github.expressivevulcan.data.NotificationSettings
import io.github.expressivevulcan.data.ThemeMode
import io.github.expressivevulcan.data.registry.StoredAccount
import io.github.expressivevulcan.ui.components.PageScaffold
import io.github.expressivevulcan.ui.components.ROW_ICON_TAG
import io.github.expressivevulcan.ui.theme.ExpressiveVulcanTheme
import org.junit.Assert.assertEquals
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

    /** [allowMaster] stands in for Android's permission answer to turning the master switch on. */
    private fun show(
        initial: NotificationSettings = NotificationSettings(),
        allowMaster: Boolean = true,
    ) {
        settings = initial
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                PageScaffold(rememberHazeState()) {
                    LazyColumn(Modifier.fillMaxSize()) {
                        notificationSection(
                            settings = settings,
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
                            onEditQuietStart = {},
                            onEditQuietEnd = {},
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

    /** Each group starts folded. */
    private fun openGroups() = listOf(R.string.notify_group_learning, R.string.notify_group_day, R.string.notify_group_school)
        .forEach { row(it).performClick() }

    private fun account(id: String, name: String, parent: Boolean) = StoredAccount(
        id = id, pupilId = 1, unitId = 1, tenantUrl = "", loginId = null, pupilName = name, classDisplay = "3A",
        databaseName = id, keyAlias = id, isParent = parent, picturePath = null, position = 0,
    )

    private fun showPage(vararg accounts: StoredAccount) = compose.setContent {
        ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
            NotificationsSettings(SettingsUiState(AppSettings(), AppLanguage.English, supportsGlassAndWallpaper = true), {}, {}, accounts = accounts.toList(), activeAccountId = "a")
        }
    }

    @Test
    fun oneAccountHasNothingToPick() {
        showPage(account("a", "Jan Kowalski", parent = false))

        text(R.string.notify_master).assertIsDisplayed()
        compose.onNodeWithTag("notify_account").assertDoesNotExist()
    }

    @Test
    fun thePickerNamesEachAccountShortlyWithItsRole() {
        showPage(account("a", "Jan Kowalski", parent = false), account("b", "Anna Nowak", parent = true))

        compose.onNodeWithText("Jan K.").assertIsDisplayed()
        compose.onNodeWithTag("notify_account").performClick()
        compose.onNodeWithText("Anna N.", substring = true).performClick()

        compose.onNodeWithTag("notify_account").assert(hasText("Anna N."))
        compose.onNodeWithTag("notify_account").assert(hasText(context.getString(R.string.account_role_parent), substring = true))
    }

    @Test
    fun offByDefault() {
        show()

        text(R.string.notify_master).assertIsOff()
        text(R.string.notify_quiet_hours).assertIsOn()
        openGroups()
        listOf(R.string.notify_grades, R.string.notify_tests, R.string.notify_absences, R.string.notify_timetable, R.string.notify_mail)
            .forEach { row(it).assertIsOn() }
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
        openGroups()
        listOf(R.string.notify_grades, R.string.notify_tests, R.string.notify_absences, R.string.notify_timetable)
            .forEach { row(it).assertIsNotEnabled() }
        row(R.string.notify_master).assertIsEnabled()

        text(R.string.notify_master).performClick()

        row(R.string.notify_interval).assertIsEnabled()
        row(R.string.notify_grades).assertIsEnabled()
    }

    @Test
    fun aGroupShowsItsCategoriesOnlyWhileOpen() {
        show(NotificationSettings(enabled = true, mail = false))

        text(R.string.notify_mail).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.notify_group_count, 3, 4)).assertExists()

        row(R.string.notify_group_school).performClick()
        row(R.string.notify_mail).assertIsOff().performClick()
        assertTrue(settings.mail)

        row(R.string.notify_group_school).performClick()
        compose.waitForIdle()
        text(R.string.notify_mail).assertDoesNotExist()
    }

    @Test
    fun newCategoriesAndQuietHoursCanBeChanged() {
        show(NotificationSettings(enabled = true))

        openGroups()
        listOf(R.string.notify_quiet_hours, R.string.notify_behaviour, R.string.notify_lucky_number, R.string.notify_school_info, R.string.notify_homework)
            .forEach { id ->
                row(id).assertIsOn().performClick()
                text(id).assertIsOff()
            }
    }

    @Test
    fun rowsHaveIcons() {
        show()

        // The master switch, interval, quiet hours, and three groups.
        compose.onAllNodesWithTag(ROW_ICON_TAG, useUnmergedTree = true).assertCountEquals(6)
    }

}
