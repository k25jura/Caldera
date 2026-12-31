package io.github.expressivevulcan.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay

/** Counts [items] as seen once the page has arrived. The rows stay marked for the visit through [rememberFresh]. */
@Composable
internal fun <T> ReviewWhenVisible(items: Set<T>, enabled: Boolean, onReview: (Set<T>) -> Unit) {
    val owner = LocalLifecycleOwner.current
    val review by rememberUpdatedState(onReview)
    if (enabled && items.isNotEmpty()) {
        LaunchedEffect(owner, items) {
            owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                delay(400L)
                review(items)
                awaitCancellation()
            }
        }
    }
}
