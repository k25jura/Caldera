package io.github.expressivevulcan.ui.navigation

import androidx.compose.animation.EnterExitState
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.ui.LocalNavAnimatedContentScope

/**
 * On a pop, NavDisplay keeps the leaving page above the returning one until its slide settles, long
 * after it has faded out. That page swallows every touch meanwhile, so a tap meant for the page
 * underneath never lands on one the user can no longer see.
 */
@Composable
internal fun <T : Any> rememberLeavingPageDecorator(): NavEntryDecorator<T> = remember {
    NavEntryDecorator { entry ->
        val leaving = LocalNavAnimatedContentScope.current.transition.targetState == EnterExitState.PostExit
        Box(Modifier.swallowTouches(leaving), propagateMinConstraints = true) { entry.Content() }
    }
}

// The Initial pass reaches this box before any child, so nothing inside sees an unconsumed touch.
private fun Modifier.swallowTouches(on: Boolean): Modifier = if (!on) this else pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
    }
}
