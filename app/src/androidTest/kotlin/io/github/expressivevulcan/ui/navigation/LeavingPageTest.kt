package io.github.expressivevulcan.ui.navigation

import androidx.activity.ComponentActivity
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.Lifecycle
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.expressivevulcan.ui.theme.AppSpring
import io.github.expressivevulcan.ui.theme.ExpressiveVulcanTheme
import io.github.expressivevulcan.data.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Full-screen pages that count their taps, moving as the app's do, so the test can tap while the leaving
 * page still slides and again once it has gone.
 */
@RunWith(AndroidJUnit4::class)
class LeavingPageTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val taps = mutableMapOf("under" to 0, "leaving" to 0, "next" to 0)
    private val backStack = mutableStateListOf("under", "leaving")

    private fun setPages() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
          ExpressiveVulcanTheme(ThemeMode.System, wallpaperColors = false, languageTag = "en") {
            val motion = remember { StackMotion() }
            NavDisplay(
                backStack = backStack,
                onBack = { backStack.removeAt(backStack.lastIndex) },
                entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberLeavingPageDecorator<String>(motion)),
                // The app's own stack motion, since the decorator times itself to it.
                transitionSpec = { motion.push(); slideInHorizontally(AppSpring.stack()) { it } togetherWith slideOutHorizontally(AppSpring.stack()) { -it / 4 } },
                popTransitionSpec = { motion.pop(gesture = false); slideInHorizontally(AppSpring.stack()) { -it / 4 } togetherWith slideOutHorizontally(AppSpring.stack()) { it } },
                entryProvider = { key ->
                    NavEntry(key) { Box(Modifier.fillMaxSize().clickable { taps[key] = taps.getValue(key) + 1 }) }
                },
            )
          }
        }
        compose.mainClock.advanceTimeBy(SETTLED_MILLIS)
    }

    private fun popAndWait(millis: Long) {
        compose.runOnIdle { backStack.removeAt(backStack.lastIndex) }
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeBy(millis)
    }

    private fun tapMiddle() {
        compose.onRoot().performTouchInput { click(center) }
        compose.mainClock.advanceTimeByFrame()
    }

    private fun assertTaps(under: Int, leaving: Int) = compose.runOnIdle {
        assertEquals("leaving", leaving, taps.getValue("leaving"))
        assertEquals("under", under, taps.getValue("under"))
    }

    @Test
    fun aTapWhileTheLeavingPageSlidesNeverReachesIt() {
        setPages()
        popAndWait(MOVING_MILLIS)
        tapMiddle()
        assertTaps(under = 0, leaving = 0)
    }

    @Test
    fun aTapOnceTheLeavingPageHasSlidOffReachesThePageUnderneath() {
        setPages()
        popAndWait(SETTLED_MILLIS)
        tapMiddle()
        assertTaps(under = 1, leaving = 0)
    }

    @Test
    fun aTapAfterThePopReachesThePageUnderneath() {
        setPages()
        popAndWait(SETTLED_MILLIS)
        tapMiddle()
        assertTaps(under = 1, leaving = 0)
    }

    private fun pushAndWait(millis: Long) {
        compose.runOnIdle { backStack.add("next") }
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeBy(millis)
    }

    /**
     * Going forward the entering page is on top, but it slides in from the right, so where it does not
     * cover yet the leaving page is still under the finger. That page must not react, whatever is there.
     */
    @Test
    fun aTapDuringAPushNeverReachesTheLeavingPage() {
        setPages()
        pushAndWait(MOVING_MILLIS)
        tapMiddle()
        compose.runOnIdle { assertEquals("leaving", 0, taps.getValue("leaving")) }
    }

    @Test
    fun aTapOnceThePushHasSettledReachesTheEnteringPage() {
        setPages()
        pushAndWait(SETTLED_MILLIS)
        tapMiddle()
        compose.runOnIdle {
            assertEquals("next", 1, taps.getValue("next"))
            assertEquals("leaving", 0, taps.getValue("leaving"))
        }
    }

    /** What a system dialog does to the activity in the middle of a pop: a regression check, as frames keep running. */
    @Test
    fun aPauseAndResumeDuringThePopLeavesThePageUnderneathTappable() {
        setPages()
        popAndWait(MOVING_MILLIS)
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.mainClock.advanceTimeBy(SETTLED_MILLIS)
        tapMiddle()
        assertTaps(under = 1, leaving = 0)
    }

    private companion object {
        /** Early in a slide, with the leaving page still mostly on screen. */
        const val MOVING_MILLIS = 40L

        /** Long after the stack spring has settled. */
        const val SETTLED_MILLIS = 1_500L
    }
}
