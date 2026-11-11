package io.github.expressivevulcan.ui.navigation

import androidx.activity.ComponentActivity
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.Lifecycle
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Full-screen pages that count their taps. Push and pop slide and fade like the app's, only with a slow
 * slide and a fast fade, so the test can tap while the leaving page fades, and again once it has faded.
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
            // Fixed durations here only make the instants in the pop known.
            val slide = tween<IntOffset>(SLIDE_MILLIS)
            val fade = tween<Float>(FADE_MILLIS)
            NavDisplay(
                backStack = backStack,
                onBack = { backStack.removeAt(backStack.lastIndex) },
                entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberLeavingPageDecorator(fade)),
                transitionSpec = { (slideInHorizontally(slide) { it / 4 } + fadeIn()) togetherWith (slideOutHorizontally(slide) { -it / 8 } + fadeOut(fade)) },
                popTransitionSpec = { (slideInHorizontally(slide) { -it / 8 } + fadeIn()) togetherWith (slideOutHorizontally(slide) { it / 4 } + fadeOut(fade)) },
                entryProvider = { key ->
                    NavEntry(key) { Box(Modifier.fillMaxSize().clickable { taps[key] = taps.getValue(key) + 1 }) }
                },
            )
        }
        compose.mainClock.advanceTimeBy(SLIDE_MILLIS * 2L)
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
    fun aTapWhileTheLeavingPageFadesNeverReachesIt() {
        setPages()
        popAndWait(FADE_MILLIS / 4L)
        tapMiddle()
        assertTaps(under = 0, leaving = 0)
    }

    @Test
    fun aTapOnceTheLeavingPageHasFadedReachesThePageUnderneath() {
        setPages()
        popAndWait(FADE_MILLIS * 3L)
        tapMiddle()
        assertTaps(under = 1, leaving = 0)
    }

    @Test
    fun aTapAfterThePopReachesThePageUnderneath() {
        setPages()
        popAndWait(SLIDE_MILLIS * 2L)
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
        pushAndWait(FADE_MILLIS / 4L)
        tapMiddle()
        compose.runOnIdle { assertEquals("leaving", 0, taps.getValue("leaving")) }
    }

    @Test
    fun aTapOnceThePushHasFadedTheLeavingPageReachesTheEnteringPage() {
        setPages()
        pushAndWait(FADE_MILLIS * 3L)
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
        popAndWait(FADE_MILLIS / 4L)
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.mainClock.advanceTimeBy(FADE_MILLIS * 3L)
        tapMiddle()
        assertTaps(under = 1, leaving = 0)
    }

    private companion object {
        const val SLIDE_MILLIS = 1_200
        const val FADE_MILLIS = 120
    }
}
