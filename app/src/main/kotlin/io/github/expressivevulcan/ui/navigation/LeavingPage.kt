package io.github.expressivevulcan.ui.navigation

import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import io.github.expressivevulcan.ui.theme.AppSpring
import io.github.expressivevulcan.ui.theme.GestureTimeline

/** How dark the page underneath gets while another sits on it. */
private const val UNDER_DIM = 0.45f
private val GestureCorner = 32.dp

/**
 * Which way the stack is moving. NavDisplay asks for a transition spec just before the pages compose
 * with it, so the specs record it here, and the pages read it as they draw. Plain fields: nothing
 * recomposes when it changes.
 */
internal class StackMotion {
    var popping = false
        private set
    var gesture = false
        private set

    fun push() {
        popping = false
        gesture = false
    }

    fun pop(gesture: Boolean) {
        popping = true
        this.gesture = gesture
    }
}

/**
 * Dims whichever page is underneath, rounds the corners of a page being swiped back, and keeps a
 * leaving page from taking touches.
 *
 * A leaving page stays composed until the whole transition settles, and on a pop NavDisplay keeps it
 * above the returning page. While it is still on screen it swallows touches; once it has slid off it
 * is no longer placed, so taps reach the page the user sees. A back gesture in progress keeps it
 * placed, so a dragged page never vanishes.
 */
@Composable
internal fun <T : Any> rememberLeavingPageDecorator(motion: StackMotion): NavEntryDecorator<T> =
    remember(motion) { NavEntryDecorator { entry -> LeavingPage(motion) { entry.Content() } } }

@Composable
private fun LeavingPage(motion: StackMotion, content: @Composable () -> Unit) {
    val transition = LocalNavAnimatedContentScope.current.transition
    val leaving = transition.targetState == EnterExitState.PostExit
    // Each runs on the same transition and spec as the movement it stands for, so they arrive together.
    // 1 while a page is off its resting place: how far it has slid, how dim the page under it is.
    val away = transition.animateFloat(
        transitionSpec = { if (motion.gesture) GestureTimeline.comeIn() else AppSpring.stack() },
    ) { if (it == EnterExitState.Visible) 0f else 1f }
    val shrunk = transition.animateFloat(
        transitionSpec = { if (motion.gesture) GestureTimeline.head(GESTURE_SHRINK_PART) else AppSpring.stack() },
    ) { if (it == EnterExitState.Visible) 0f else 1f }
    val slid = transition.animateFloat(
        transitionSpec = { if (motion.gesture) GestureTimeline.throwOff() else AppSpring.stack() },
    ) { if (it == EnterExitState.Visible) 0f else 1f }
    val offScreen by remember(slid) { derivedStateOf { slid.value >= OFF_SCREEN } }
    // Only a popped page sits on top as it leaves; a pushed one goes under the new page and needs no hiding.
    val gone = leaving && motion.popping && offScreen && !transition.isSeeking
    Box(
        Modifier
            .leavingPage(gone = gone, guarded = leaving && !gone)
            .graphicsLayer {
                // A closing page is a card on its way out: swiped, it rounds as it shrinks; closed any other
                // way, it rounds in the first stretch of its slide.
                val closing = motion.popping && transition.targetState == EnterExitState.PostExit
                val rounded = if (motion.gesture) shrunk.value else (slid.value / CORNER_PART).coerceAtMost(1f)
                val radius = if (closing) GestureCorner.toPx() * rounded else 0f
                shape = if (radius > 0f) RoundedCornerShape(radius) else RectangleShape
                clip = radius > 0f
            }
            .drawWithContent {
                drawContent()
                // Underneath is the page leaving on a push, and the page returning on a pop.
                val under = if (motion.popping) transition.targetState == EnterExitState.Visible else transition.targetState == EnterExitState.PostExit
                val dim = if (under) away.value * UNDER_DIM else 0f
                if (dim > 0f) drawRect(Color.Black, alpha = dim)
            },
        propagateMinConstraints = true,
    ) {
        content()
    }
}

/** How much of a back swipe's timeline the page takes to shrink into a card. */
internal const val GESTURE_SHRINK_PART = 0.3f

/** How much of its slide a page closed without a swipe takes to round its corners fully. */
private const val CORNER_PART = 0.15f

/** A popped page this far along its slide is past the screen's edge. */
private const val OFF_SCREEN = 0.995f

// An unplaced page draws nothing and takes no touches. The Initial pass reaches the box before any child.
private fun Modifier.leavingPage(gone: Boolean, guarded: Boolean): Modifier = when {
    gone -> layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) {}
    }
    guarded -> pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    }
    else -> this
}
