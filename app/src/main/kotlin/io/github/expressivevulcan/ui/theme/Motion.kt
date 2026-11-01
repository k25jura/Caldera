package io.github.expressivevulcan.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring

/** The springs for movement the Material motion scheme has no name for. */
object AppSpring {
    /** Switching a view in place. It never overshoots, because the clip would cut the overshoot off. */
    fun <T> view(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 450f)

    /** Moving between pages. Critically damped, so the nav indicator never runs past the first or last tab. */
    fun <T> nav(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 420f)

    /** A handle following a finger. */
    fun <T> handle(): SpringSpec<T> = spring(dampingRatio = 0.85f, stiffness = 500f)
}
