package io.github.expressivevulcan.ui.navigation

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
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.IntOffset
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Two full-screen pages that count their taps, with a slow pop so the test can tap in the middle of it. */
@RunWith(AndroidJUnit4::class)
class LeavingPageTest {

    @get:Rule
    val compose = createComposeRule()

    private val taps = mutableMapOf("under" to 0, "leaving" to 0)
    private val backStack = mutableStateListOf("under", "leaving")

    private fun setPages() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            // A fixed duration here only makes "the middle of the pop" a known instant.
            val slide = tween<IntOffset>(POP_MILLIS)
            NavDisplay(
                backStack = backStack,
                onBack = { backStack.removeAt(backStack.lastIndex) },
                entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberLeavingPageDecorator()),
                transitionSpec = { slideInHorizontally(slide) togetherWith slideOutHorizontally(slide) },
                popTransitionSpec = { (slideInHorizontally(slide) { -it / 8 } + fadeIn()) togetherWith (slideOutHorizontally(slide) { it / 4 } + fadeOut()) },
                entryProvider = { key ->
                    NavEntry(key) { Box(Modifier.fillMaxSize().clickable { taps[key] = taps.getValue(key) + 1 }) }
                },
            )
        }
        compose.mainClock.advanceTimeBy(POP_MILLIS * 2L)
    }

    private fun pop() {
        compose.runOnIdle { backStack.removeAt(backStack.lastIndex) }
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeBy(POP_MILLIS / 3L)
    }

    private fun tapMiddle() {
        compose.onRoot().performTouchInput { click(center) }
        compose.mainClock.advanceTimeByFrame()
    }

    @Test
    fun aTapDuringAPopNeverReachesTheLeavingPage() {
        setPages()
        pop()
        tapMiddle()
        compose.runOnIdle { assertEquals(0, taps.getValue("leaving")) }
    }

    @Test
    fun aTapAfterThePopReachesThePageUnderneath() {
        setPages()
        pop()
        compose.mainClock.advanceTimeBy(POP_MILLIS * 2L)
        tapMiddle()
        compose.runOnIdle {
            assertEquals(1, taps.getValue("under"))
            assertEquals(0, taps.getValue("leaving"))
        }
    }

    private companion object {
        const val POP_MILLIS = 1_200
    }
}
