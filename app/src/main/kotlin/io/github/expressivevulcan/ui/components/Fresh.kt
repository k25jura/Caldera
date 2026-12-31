package io.github.expressivevulcan.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember

/** Changes when the person marks everything read, which also takes the marks off the page being looked at. */
val LocalFreshRound = compositionLocalOf { 0 }

private class Held<T> {
    var keys: Set<T> = emptySet()
}

/**
 * Everything that was unread at any time since this page opened. A page counts as read the moment it is seen, so
 * its badge clears at once, but what was new on it stays marked until the page is left. Otherwise the mark goes
 * out before anyone can see which row it was on.
 */
@Composable
internal fun <T> rememberFresh(unread: Set<T>): Set<T> {
    val round = LocalFreshRound.current
    val held = remember(round) { Held<T>() }
    // Just after everything is marked read the old set is still coming in, and holding it would bring the marks back.
    val stale = remember(round) { if (round > 0) unread else emptySet() }
    held.keys = held.keys + (unread - stale)
    return held.keys
}
