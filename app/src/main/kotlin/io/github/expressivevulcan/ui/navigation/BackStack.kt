package io.github.expressivevulcan.ui.navigation

// The outgoing page stays tappable during its exit animation, so a double tap reaches these twice.

/** NavDisplay throws on an empty stack, so the root always stays. */
internal fun <T> MutableList<T>.popIfNotRoot() {
    if (size > 1) removeAt(lastIndex)
}

/** A duplicate entry would make the next Back appear to do nothing. */
internal fun <T> MutableList<T>.pushIfNew(route: T) {
    if (lastOrNull() != route) add(route)
}
