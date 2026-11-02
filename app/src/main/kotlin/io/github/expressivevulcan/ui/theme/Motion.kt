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

    /** A page settling, and everything that moves with one. It matches the pager's own fling, which never bounces. */
    fun <T> page(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow)

    /** A sheet opening past its end and settling back. */
    fun <T> sheetOpen(): SpringSpec<T> = spring(dampingRatio = 0.62f, stiffness = 420f)

    /** A sheet closing. It stops without overshoot, because nothing can show past the closed line. */
    fun <T> sheetClose(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 500f)
}
