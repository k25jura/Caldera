package io.github.expressivevulcan.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned

/** Keep tracking the original finger when the overlay appears above its button. */
internal class MenuDrag {
    private val targets = mutableMapOf<Int, Pair<LayoutCoordinates, () -> Unit>>()
    private var anchor: LayoutCoordinates? = null
    var holding by mutableStateOf(false)
        private set
    var hovered by mutableIntStateOf(-1)
        private set

    fun start() { holding = true }
    fun reset() {
        holding = false
        hovered = -1
    }

    private fun hit(point: Offset): Int {
        val root = anchor?.takeIf { it.isAttached }?.localToRoot(point) ?: return -1
        return targets.entries.firstOrNull { (_, entry) ->
            entry.first.isAttached && root in entry.first.boundsInRoot()
        }?.key ?: -1
    }

    fun placeAnchor(coordinates: LayoutCoordinates) { anchor = coordinates }

    fun placeTarget(index: Int, bounds: LayoutCoordinates, action: () -> Unit) {
        targets[index] = bounds to action
    }

    fun removeTarget(index: Int) { targets.remove(index) }

    fun track(point: Offset, released: Boolean) {
        if (!holding) return
        hovered = hit(point)
        if (released) {
            val action = targets[hovered]?.second
            reset()
            action?.invoke()
        }
    }
}

internal fun Modifier.menuTrigger(drag: MenuDrag) =
    onGloballyPositioned(drag::placeAnchor).pointerInput(drag) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val finger = event.changes.singleOrNull()?.takeIf { it.id == down.id } ?: break
                    drag.track(finger.position, released = !finger.pressed)
                    if (!finger.pressed) break
                }
            } finally { drag.reset() }
        }
    }

@Composable
internal fun Modifier.menuTarget(drag: MenuDrag?, index: Int, onSelect: () -> Unit): Modifier {
    if (drag == null) return this
    val action by rememberUpdatedState(onSelect)
    DisposableEffect(drag, index) { onDispose { drag.removeTarget(index) } }
    return onGloballyPositioned { bounds -> drag.placeTarget(index, bounds) { action() } }
}
