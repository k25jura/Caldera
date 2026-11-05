package io.github.expressivevulcan.ui.navigation

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import kotlinx.coroutines.delay

/**
 * On a pop, NavDisplay keeps the leaving page above the returning one until the slide settles, long
 * after the page has faded out. While it is still fading it swallows touches; once [fadeSpec], the
 * spec its fadeOut uses, has run out it is no longer placed, so taps reach the page the user sees.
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
    // The guard never outlives a leave: a resume or the time limit ends it, and a new leave starts it again.
    var released by remember { mutableStateOf(false) }
    LaunchedEffect(leaving) {
        released = false
        if (leaving) {
            delay(GUARD_LIMIT_MILLIS)
            released = true
        }
    }
    val owner = LocalActivity.current as? LifecycleOwner
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) released = true }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }
    Box(Modifier.leavingPage(gone = leaving && faded, guarded = leaving && !faded && !released), propagateMinConstraints = true) {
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

// Far above any fade in the app, so it only ever ends a leave that something interrupted.
private const val GUARD_LIMIT_MILLIS = 1_000L
