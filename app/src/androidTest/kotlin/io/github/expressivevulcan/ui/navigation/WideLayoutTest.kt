package io.github.expressivevulcan.ui.navigation

import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onParent
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.expressivevulcan.ExpressiveVulcanApp
import io.github.expressivevulcan.MainActivity
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.ThemeMode
import io.github.expressivevulcan.ui.format.weekdayDayMonth
import io.github.expressivevulcan.ui.theme.ExpressiveVulcanTheme
import io.github.expressivevulcan.updates.UpdatesScreen
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val WINDOW_WIDTH_DP = 1000f

/** The app in a wide window. The density is lowered for it, so any phone counts as one without being turned. */
@RunWith(AndroidJUnit4::class)
class WideLayoutTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val container get() = ApplicationProvider.getApplicationContext<ExpressiveVulcanApp>().container
    private val locale get() = compose.activity.resources.configuration.locales[0]

    private fun text(id: Int) = compose.activity.getString(id)
    private fun click(id: Int) =
        compose.onAllNodes((hasText(text(id)) or hasContentDescription(text(id))) and hasClickAction()).onLast().performClick()
    private fun left(tag: String) = compose.onNodeWithTag(tag).getBoundsInRoot().left
    private fun dayTitle(date: LocalDate) = weekdayDayMonth(date, locale).replaceFirstChar { it.titlecase(locale) }

    private fun waitForTag(tag: String) =
        compose.waitUntil(15_000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }

    private fun openMail() {
        click(R.string.action_more_pages)
        compose.waitForIdle()
        click(R.string.journal_mail)
        waitForTag("mail_avatar")
    }

    @Before
    fun openWide() {
        runBlocking {
            container.accountsReady.first { it }
            container.accounts.activeRepository.value.loadSampleData()
        }
        waitForTag("tab_bar")
        compose.activityRule.scenario.onActivity { activity ->
            val density = activity.window.decorView.width / WINDOW_WIDTH_DP
            activity.setContent {
                CompositionLocalProvider(LocalDensity provides Density(density, 1f)) {
                    ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                        if (updates) UpdatesScreen(container) {} else AppNavigation(container)
                    }
                }
            }
        }
        waitForTag("today_now")
    }

    private var updates by mutableStateOf(false)

    @Test
    fun aPageWithOneColumnKeepsItsButtonAsWideAsTheColumn() {
        updates = true
        compose.waitForIdle()
        // The button's own text changes with the check, so it is found by where it is.
        val button = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes().maxBy { it.boundsInRoot.bottom }.boundsInRoot
        val page = compose.onRoot().fetchSemanticsNode().boundsInRoot
        assertTrue("$button in $page", button.width <= page.width * 640 / WINDOW_WIDTH_DP + 1)
        assertEquals(page.center.x, button.center.x, 2f)
    }

    @Test
    fun theRailStandsBesideThePageAndHoldsTheAccount() {
        val rail = compose.onNodeWithTag("tab_bar").getBoundsInRoot()
        assertTrue(rail.right <= left("today_now"))
        assertTrue(compose.onNodeWithTag("avatar_button").getBoundsInRoot().bottom <= rail.top)
    }

    @Test
    fun aDragAlongTheRailOpensTheTabItEndsOn() {
        compose.onNodeWithTag("tab_bar").performTouchInput {
            swipe(Offset(centerX, height * .125f), Offset(centerX, height * .875f), 400)
        }
        compose.waitForIdle()
        compose.onNode(hasText(text(R.string.tab_attendance)) and hasAnyAncestor(hasTestTag("tab_bar"))).assertIsSelected()
    }

    @Test
    fun aSwipeOfTheDayMovesTheSelectionInTheMonthBesideIt() {
        click(R.string.tab_timetable)
        compose.waitForIdle()
        val today = LocalDate.now()
        compose.onNodeWithTag("calendar_day_$today").assertIsDisplayed()
        compose.onNodeWithText(dayTitle(today)).assertIsDisplayed()

        compose.onRoot().performTouchInput { swipe(Offset(width * .92f, height * .4f), Offset(width * .6f, height * .4f), 120) }
        compose.waitForIdle()

        compose.onNodeWithText(dayTitle(today.plusDays(1))).assertIsDisplayed()
        compose.onNodeWithTag("calendar_day_${today.plusDays(1)}").assertIsDisplayed()
    }

    @Test
    fun theYearTakesThePlaceOfTheDayAndLeavesTheMonth() {
        click(R.string.tab_attendance)
        compose.waitForIdle()
        compose.onNodeWithTag("view_switch_1").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("calendar").assertIsDisplayed()
        compose.onAllNodesWithText(dayTitle(LocalDate.now())).fetchSemanticsNodes().let { assertEquals(0, it.size) }
    }

    @Test
    fun aSubjectOpensBesideItsListAndStaysOpenOnASecondTap() {
        click(R.string.tab_grades)
        compose.waitForIdle()
        val inPane = hasText("Fizyka") and hasAnyAncestor(hasTestTag("subject_pane"))
        repeat(2) {
            compose.onAllNodesWithText("Fizyka").onFirst().performClick()
            compose.waitForIdle()
            compose.onNode(inPane).assertIsDisplayed()
        }
    }

    @Test
    fun aMessageOpensBesideTheListAndAnotherTakesItsPlace() {
        openMail()
        compose.onNodeWithText(text(R.string.pane_pick_message)).assertIsDisplayed()
        repeat(2) { index ->
            compose.onAllNodesWithTag("mail_avatar")[index].onParent().performTouchInput { down(center); up() }
            compose.waitForIdle()
            compose.onNodeWithText(text(R.string.journal_reply)).assertIsDisplayed()
        }
        // One step back clears the pane, whatever number of messages were read, and the next leaves the mail.
        Espresso.pressBack()
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.pane_pick_message)).assertIsDisplayed()
        Espresso.pressBack()
        waitForTag("today_now")
    }

    @Test
    fun theListsBackButtonClosesThePageBesideItToo() {
        openMail()
        compose.onAllNodesWithTag("mail_avatar").onFirst().onParent().performTouchInput { down(center); up() }
        compose.waitForIdle()
        click(R.string.action_back)
        waitForTag("today_now")
    }
}
