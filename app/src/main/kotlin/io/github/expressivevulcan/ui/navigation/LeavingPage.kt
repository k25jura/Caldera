package io.github.expressivevulcan.ui.navigation

import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import io.github.expressivevulcan.ui.components.LocalPageHeaderAlpha
import io.github.expressivevulcan.ui.components.LocalPane
import io.github.expressivevulcan.ui.theme.AppSpring
import io.github.expressivevulcan.ui.theme.GestureTimeline
import io.github.expressivevulcan.ui.theme.LocalAppTokens
import io.github.expressivevulcan.ui.theme.fine

/** How dark the page underneath gets while another sits on it. */
private const val UNDER_DIM = 0.45f
private const val GESTURE_UNDER_DIM = 0.6f
private val GestureCorner = 36.dp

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
 * above the returning page. It swallows touches while it exits. The same placed layer follows the
 * transition through release or cancellation, so a recomposition cannot bring it back for a frame.
 */
@Composable
internal fun <T : Any> rememberLeavingPageDecorator(motion: StackMotion): NavEntryDecorator<T> =
    remember(motion) { NavEntryDecorator { entry ->
            // Two pages side by side move as the one card their scene makes of them.
            if (LocalPane.current == null) LeavingPage(motion) { entry.Content() } else entry.Content()
        }
    }

/** The same for what a scene makes of several pages. */
@Composable
internal fun LeavingPage(motion: StackMotion, content: @Composable () -> Unit) {
    val transition = LocalNavAnimatedContentScope.current.transition
    val leaving = transition.targetState == EnterExitState.PostExit
    // Each runs on the same transition and spec as the movement it stands for, so they arrive together.
    // 1 while a page is off its resting place: how far it has slid, how dim the page under it is.
    val away = transition.animateFloat(
        transitionSpec = { if (motion.gesture) GestureTimeline.comeIn() else AppSpring.stack<Float>().fine() },
    ) { if (it == EnterExitState.Visible) 0f else 1f }
    val shrunk = transition.animateFloat(
        transitionSpec = { if (motion.gesture) GestureTimeline.head(GESTURE_SHRINK_PART) else AppSpring.stack<Float>().fine() },
    ) { if (it == EnterExitState.Visible) 0f else 1f }
    val slid = transition.animateFloat(
        transitionSpec = { if (motion.gesture) GestureTimeline.follow() else AppSpring.stack<Float>().fine() },
    ) { if (it == EnterExitState.Visible) 0f else 1f }
    val scrim = MaterialTheme.colorScheme.scrim
    val headerOpacity = remember(away) { { if (motion.gesture) 1f else 1f - 0.65f * away.value.coerceIn(0f, 1f) } }
    Box(
        Modifier
            .guardLeavingPage(leaving)
            .graphicsLayer {
                // A closing page is a card on its way out: swiped, it rounds as it shrinks; closed any other
                // way, it rounds in the first stretch of its slide.
                val closing = motion.popping && transition.targetState == EnterExitState.PostExit
                val rounded = if (motion.gesture) shrunk.value else (slid.value / CORNER_PART).coerceAtMost(1f)
                val radius = if (closing) GestureCorner.toPx() * rounded else 0f
                shape = if (radius > 0f) RoundedCornerShape(radius) else RectangleShape
                clip = radius > 0f
            }
            .background(LocalAppTokens.current.pageBackground)
            .drawWithContent {
                drawContent()
                // Underneath is the page leaving on a push, and the page returning on a pop.
                val under = if (motion.popping) transition.targetState == EnterExitState.Visible else transition.targetState == EnterExitState.PostExit
                // Swiped, it clears with the finger, not with its own quicker drift.
                val dim = if (!under) 0f else if (motion.gesture) slid.value * GESTURE_UNDER_DIM else away.value * UNDER_DIM
                if (dim > 0f) drawRect(scrim, alpha = dim)
            },
        propagateMinConstraints = true,
    ) {
        CompositionLocalProvider(LocalPageHeaderAlpha provides headerOpacity, content = content)
    }
}

/** How much of a back swipe's timeline the page takes to shrink into a card. */
internal const val GESTURE_SHRINK_PART = 0.3f

/** How much of its slide a page closed without a swipe takes to round its corners fully. */
private const val CORNER_PART = 0.15f

// The Initial pass reaches the box before any child.
private fun Modifier.guardLeavingPage(leaving: Boolean): Modifier =
    if (leaving) pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    } else this
