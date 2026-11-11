package io.github.expressivevulcan.ui.navigation

import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.ui.LocalNavAnimatedContentScope

/**
 * A leaving page stays composed until the whole transition settles, long after it has faded out, and
 * on a pop NavDisplay keeps it above the returning page. While it still fades it swallows touches;
 * once [fadeSpec], the spec of its fadeOut, has run out it is no longer placed, so taps reach the page
 * the user sees. A predictive back gesture in progress keeps it placed, so a dragged page never vanishes.
 */
@Composable
internal fun <T : Any> rememberLeavingPageDecorator(fadeSpec: FiniteAnimationSpec<Float>): NavEntryDecorator<T> =
    remember(fadeSpec) { NavEntryDecorator { entry -> LeavingPage(fadeSpec) { entry.Content() } } }

@Composable
private fun LeavingPage(fadeSpec: FiniteAnimationSpec<Float>, content: @Composable () -> Unit) {
    val transition = LocalNavAnimatedContentScope.current.transition
    val leaving = transition.targetState == EnterExitState.PostExit
    // Runs on the same transition as the page's fadeOut, so it reaches 0 when the page is out of sight.
    val shown = transition.animateFloat(transitionSpec = { fadeSpec }) { if (it == EnterExitState.PostExit) 0f else 1f }
    val faded by remember(shown) { derivedStateOf { shown.value == 0f } }
    val gone = leaving && faded && !transition.isSeeking
    Box(Modifier.leavingPage(gone = gone, guarded = leaving && !gone), propagateMinConstraints = true) {
        content()
    }
}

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
