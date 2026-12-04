package io.github.expressivevulcan.ui.components

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/** Claim a drag only after touch slop, so tapping and long-press still work. */
@Composable
internal fun Modifier.swipeStep(
    orientation: Orientation,
    enabled: Boolean = true,
    onStep: (Int) -> Unit,
): Modifier {
    val step by rememberUpdatedState(onStep)
    if (!enabled) return this
    return pointerInput(orientation) {
        val threshold = (if (orientation == Orientation.Vertical) 18.dp else 26.dp).toPx()
        var distance = 0f
        val drag: (PointerInputChange, Float) -> Unit = { change, amount ->
            change.consume()
            distance += amount
        }
        val finish: () -> Unit = {
            if (distance <= -threshold) step(1)
            if (distance >= threshold) step(-1)
        }
        if (orientation == Orientation.Vertical) {
            detectVerticalDragGestures(onDragStart = { distance = 0f }, onDragEnd = finish, onVerticalDrag = drag)
        } else {
            detectHorizontalDragGestures(onDragStart = { distance = 0f }, onDragEnd = finish, onHorizontalDrag = drag)
        }
    }
}
