package io.github.expressivevulcan.ui.navigation

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.expressivevulcan.ExpressiveVulcanApp
import io.github.expressivevulcan.MainActivity
import io.github.expressivevulcan.R
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Runs on the sample pupil. Needs an unlocked phone, and the test run uninstalls the app afterwards. */
@RunWith(AndroidJUnit4::class)
class AppNavigationTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun text(id: Int) = compose.activity.getString(id)

    private fun assertTitle(id: Int) {
        compose.waitUntil(WAIT_MILLIS) {
            runCatching { compose.onNodeWithTag("page_title").assertTextEquals(text(id)) }.isSuccess
        }
    }

    @Before
    fun loadSamplePupil() {
        runBlocking {
            ApplicationProvider.getApplicationContext<ExpressiveVulcanApp>().container.repository.loadSampleData()
        }
        assertTitle(R.string.tab_today)
    }

    @Test
    fun tabsChangeThePage() {
        compose.onNodeWithContentDescription(text(R.string.tab_grades)).performClick()
        assertTitle(R.string.tab_grades)
        compose.onNodeWithContentDescription(text(R.string.tab_timetable)).performClick()
        assertTitle(R.string.tab_timetable)
        compose.onNodeWithContentDescription(text(R.string.tab_attendance)).performClick()
        assertTitle(R.string.tab_attendance)
    }

    @Test
    fun subPagesPushAndComeBackToTheSameTab() {
        compose.onNodeWithContentDescription(text(R.string.tab_grades)).performClick()
        assertTitle(R.string.tab_grades)

        openSettings()

        Espresso.pressBack()
        assertTitle(R.string.account_title)
        compose.onNodeWithContentDescription(text(R.string.action_back)).performClick()
        assertTitle(R.string.tab_grades)
    }

    @Test
    fun switchingTabsKeepsAnExpandedSubject() {
        compose.onNodeWithContentDescription(text(R.string.tab_grades)).performClick()
        assertTitle(R.string.tab_grades)
        compose.onNodeWithText("Matematyka").performClick()
        compose.waitUntil(WAIT_MILLIS) {
            compose.onAllNodesWithText("Praca domowa").fetchSemanticsNodes().isNotEmpty()
        }

        compose.onNodeWithContentDescription(text(R.string.tab_today)).performClick()
        assertTitle(R.string.tab_today)
        compose.onNodeWithContentDescription(text(R.string.tab_grades)).performClick()
        assertTitle(R.string.tab_grades)

        compose.waitUntil(WAIT_MILLIS) {
            compose.onAllNodesWithText("Praca domowa").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun recreatingTheActivityKeepsThePage() {
        openSettings()

        compose.activityRule.scenario.recreate()

        assertTitle(R.string.settings_title)
    }

    private fun openSettings() {
        compose.onNodeWithText("JP").performClick()
        assertTitle(R.string.account_title)
        compose.onNodeWithText(text(R.string.settings_title)).performClick()
        assertTitle(R.string.settings_title)
    }

    private companion object {
        const val WAIT_MILLIS = 5_000L
    }
}
