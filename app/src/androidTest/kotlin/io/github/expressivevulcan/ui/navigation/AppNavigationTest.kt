package io.github.expressivevulcan.ui.navigation

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.core.os.LocaleListCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.expressivevulcan.ExpressiveVulcanApp
import io.github.expressivevulcan.MainActivity
import io.github.expressivevulcan.R
import io.github.expressivevulcan.ui.format.weekdayDayMonth
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Runs on the sample pupil in the `qa` build, so the real app is untouched. Needs an unlocked phone. */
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

    /** Today's title is the date, so it is compared with the phone's own rendering of it. */
    private fun assertTodayTitle() {
        val locale = compose.activity.resources.configuration.locales[0]
        compose.waitUntil(WAIT_MILLIS) {
            // Read the date on every try, so a midnight during the wait can't strand the test on yesterday.
            val date = weekdayDayMonth(LocalDate.now(), locale).replaceFirstChar { it.titlecase(locale) }
            runCatching { compose.onNodeWithTag("page_title").assertTextEquals(date) }.isSuccess
        }
    }

    @Before
    fun loadSamplePupil() {
        runBlocking {
            ApplicationProvider.getApplicationContext<ExpressiveVulcanApp>().container.repository.loadSampleData()
        }
        assertTodayTitle()
    }

    @After
    fun restoreTheLanguage() {
        compose.runOnUiThread { AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList()) }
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
    fun aSubjectExpandsInPlace() {
        compose.onNodeWithContentDescription(text(R.string.tab_grades)).performClick()
        assertTitle(R.string.tab_grades)

        compose.onNodeWithText("Matematyka").performClick()
        compose.waitUntil(WAIT_MILLIS) {
            compose.onAllNodesWithText("Praca domowa").fetchSemanticsNodes().isNotEmpty()
        }

        compose.onNodeWithText("Praca domowa").assertIsDisplayed()
        assertTitle(R.string.tab_grades)
    }

    @Test
    fun behaviourExpandsInPlace() {
        compose.onNodeWithContentDescription(text(R.string.tab_grades)).performClick()
        assertTitle(R.string.tab_grades)

        val prefix = text(R.string.grades_behaviour_total).substringBefore("%")
        val list = compose.onNode(hasScrollToNodeAction())
        list.performScrollToNode(hasText(prefix, substring = true))
        compose.onNodeWithText(prefix, substring = true).performClick()
        compose.waitForIdle()

        list.performScrollToNode(hasText("Punkty na początek semestru", substring = true))
        compose.onNodeWithText("Punkty na początek semestru", substring = true).assertIsDisplayed()
        assertTitle(R.string.tab_grades)
    }

    @Test
    fun switchingTabsKeepsTheChosenView() {
        compose.onNodeWithContentDescription(text(R.string.tab_grades)).performClick()
        assertTitle(R.string.tab_grades)
        compose.onNodeWithTag("view_switch_1").performClick()
        compose.waitForIdle()

        compose.onNodeWithContentDescription(text(R.string.tab_today)).performClick()
        assertTodayTitle()
        compose.onNodeWithContentDescription(text(R.string.tab_grades)).performClick()
        assertTitle(R.string.tab_grades)

        compose.onNodeWithTag("view_switch_1").assertIsSelected()
    }

    @Test
    fun recreatingTheActivityKeepsThePage() {
        openSettings()

        compose.activityRule.scenario.recreate()

        assertTitle(R.string.settings_title)
    }

    @Test
    fun choosingALanguageKeepsTheSettingsPage() {
        openSettings()
        compose.onNodeWithText(text(R.string.settings_language)).performClick()

        compose.onNodeWithText(text(R.string.language_pl)).performClick()

        assertTitle(R.string.settings_title)
        compose.waitUntil(WAIT_MILLIS) {
            compose.onAllNodesWithText("Ustawienia").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun testsOpensFromTheMoreButton() {
        openTests()
    }

    @Test
    fun leavingTestsGivesThePillItsSelectionBack() {
        openTests()

        compose.onNodeWithContentDescription(text(R.string.tab_grades)).performClick()

        assertTitle(R.string.tab_grades)
    }

    private fun openTests() {
        compose.onNodeWithContentDescription(text(R.string.action_more_pages)).performClick()
        compose.onNodeWithText(text(R.string.tab_tests)).performClick()
        assertTitle(R.string.tab_tests)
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
