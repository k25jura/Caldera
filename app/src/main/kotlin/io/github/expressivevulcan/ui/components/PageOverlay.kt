package io.github.expressivevulcan.ui.components

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import dev.chrisbanes.haze.HazeState

/**
 * The layer above a page where everything floating lives. A popup is a separate window that glass
 * cannot blur through, and a blur source must not contain its own glass, so neither fits inside the
 * page's content.
 */
@Stable
class PageOverlay(val hazeState: HazeState) {
    private val slots = mutableStateListOf<State<@Composable BoxScope.() -> Unit>>()

    internal fun add(slot: State<@Composable BoxScope.() -> Unit>) {
        slots += slot
    }

    internal fun remove(slot: State<@Composable BoxScope.() -> Unit>) {
        slots -= slot
    }

    @Composable
    internal fun BoxScope.Slots() {
        slots.forEach { slot ->
            key(slot) { slot.value(this) }
        }
    }
}

val LocalPageOverlay = staticCompositionLocalOf<PageOverlay> { error("No PageOverlay: wrap in PageScaffold") }

/** The current tab's fade, for overlay content that composes outside the tab but should leave with it. */
val LocalTabAlpha = compositionLocalOf<() -> Float> { { 1f } }

/** How far below its place the current tab still sits as it arrives, in pixels, for overlay content to follow. */
val LocalTabRise = compositionLocalOf<() -> Float> { { 0f } }

/** The current view's offset in page widths, for overlay content that should slide with it. */
val LocalPageOffset = compositionLocalOf<() -> Float> { { 0f } }

/**
 * Shows [content] in the overlay for as long as this is composed. It composes elsewhere in the tree,
 * so state it needs to keep across a removal belongs to the caller.
 */
@Composable
fun PageOverlaySlot(content: @Composable BoxScope.() -> Unit) {
    val overlay = LocalPageOverlay.current
    val current = rememberUpdatedState(content)
    DisposableEffect(overlay, current) {
        overlay.add(current)
        onDispose { overlay.remove(current) }
    }
}
