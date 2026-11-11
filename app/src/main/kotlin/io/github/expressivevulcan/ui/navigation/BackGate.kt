package io.github.expressivevulcan.ui.navigation

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.NavigationEventHandler
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.NavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner

/**
 * How long a back swipe must still be going before it becomes a predictive one. A flick that ends
 * sooner reaches the pages as a plain back, the same as the back button, and closes the page the same way.
 */
private const val HOLD_MILLIS = 140L

/**
 * Gives [content] its own back dispatcher and sits between it and the system's. Everything inside,
 * the page stack and any page's own back handler alike, gets its back events from here.
 *
 * Navigation 3 turns every back swipe into its predictive animation, and finishes one on a linear clock,
 * so a quick flick crawled to its end and could leave pages tangled. Here a flick is passed on as a
 * plain back. A swipe still held after [HOLD_MILLIS] is passed on as a gesture, with its progress
 * counted from that moment, so the page starts moving from where it is rather than jumping.
 */
@Composable
internal fun BackGate(content: @Composable () -> Unit) {
    val outer = checkNotNull(LocalNavigationEventDispatcherOwner.current).navigationEventDispatcher
    val inner = remember { NavigationEventDispatcher() }
    val input = remember { GateInput() }
    val gate = remember(input) { GateHandler(input) }
    DisposableEffect(inner, input) {
        inner.addInput(input)
        onDispose {
            inner.removeInput(input)
            inner.dispose()
        }
    }
    // Only while something inside wants back; otherwise the system's own back, such as leaving the app, runs.
    LaunchedEffect(gate) { snapshotFlow { input.hasEnabledHandlers }.collect { gate.isBackEnabled = it } }
    LifecycleStartEffect(outer, gate) {
        outer.addHandler(gate)
        onStopOrDispose { gate.remove() }
    }
    val owner = remember(inner) {
        object : NavigationEventDispatcherOwner {
            override val navigationEventDispatcher = inner
        }
    }
    CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides owner, content = content)
}

/** Feeds the inner dispatcher, and reports whether anything inside handles back. */
private class GateInput : NavigationEventInput() {
    var hasEnabledHandlers by mutableStateOf(false)
        private set

    override fun onHasEnabledHandlersChanged(hasEnabledHandlers: Boolean) {
        this.hasEnabledHandlers = hasEnabledHandlers
    }

    fun started(event: NavigationEvent) = dispatchOnBackStarted(event)

    fun progressed(event: NavigationEvent) = dispatchOnBackProgressed(event)

    fun completed() = dispatchOnBackCompleted()

    fun cancelled() = dispatchOnBackCancelled()
}

/** Takes the system's back events and decides, by how long the swipe lasts, how they go on. */
private class GateHandler(private val input: GateInput) :
    NavigationEventHandler<NavigationEventInfo>(NavigationEventInfo.None, isBackEnabled = false) {
    private var startedAt = 0L
    private var handedOn = false
    private var base = 0f

    override fun onBackStarted(event: NavigationEvent) {
        startedAt = SystemClock.uptimeMillis()
        handedOn = false
    }

    override fun onBackProgressed(event: NavigationEvent) {
        if (!handedOn && SystemClock.uptimeMillis() - startedAt >= HOLD_MILLIS) {
            handedOn = true
            base = event.progress
            input.started(event.from(base))
        }
        if (handedOn) input.progressed(event.from(base))
    }

    override fun onBackCompleted() {
        // Without a start this arrives as a plain back, as a button press does.
        input.completed()
        handedOn = false
    }

    override fun onBackCancelled() {
        // A flick let go of before it was handed on never reached the pages, so there is nothing to undo.
        if (handedOn) input.cancelled()
        handedOn = false
    }
}

/** The event with its progress counted from [base] rather than from the swipe's start. */
private fun NavigationEvent.from(base: Float) = NavigationEvent(
    swipeEdge = swipeEdge,
    progress = if (base >= 1f) 0f else ((progress - base) / (1f - base)).coerceIn(0f, 1f),
    touchX = touchX,
    touchY = touchY,
    frameTimeMillis = frameTimeMillis,
)
