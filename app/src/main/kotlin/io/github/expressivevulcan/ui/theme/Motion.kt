package io.github.expressivevulcan.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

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

    /**
     * A page sliding over another across the full width, or off it. Quick off the mark, because a spring
     * from rest starts slowly and a slow start reads as stiff, and critically damped, so nothing shows past
     * the screen's edge.
     */
    fun <T> stack(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 700f)

    /** A quick fade, for content giving way to other content in place. */
    fun <T> stackFade(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 520f)

    /** A tab fading through to another, and the drift that comes with it. */
    fun <T> tab(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 340f)
}

/**
 * The one place motion runs on a clock rather than a spring. A back gesture seeks this timeline by the
 * finger's progress, so its curves are shaped against the finger rather than against time: a spring would
 * run ahead of the finger, and the page would be mostly gone a quarter of the way through the swipe.
 */
object GestureTimeline {
    // Short, because a swipe let go of finishes its timeline linearly in the time left of it, and this
    // keeps that as quick as the back button.
    const val MILLIS = 260

    /** The first [part] of the timeline, then held: what has to be done early in the swipe. */
    fun <T> head(part: Float): TweenSpec<T> = tween((part * MILLIS).toInt(), easing = LinearEasing)

    /** Tracks the finger across the page, with a soft start and finish. */
    fun <T> follow(): TweenSpec<T> = tween(MILLIS, easing = CubicBezierEasing(0.25f, 0.1f, 0.7f, 0.9f))

    /** Keep the outgoing page readable until the previous page is visible. */
    fun <T> fadeAway(): TweenSpec<T> = tween(
        durationMillis = MILLIS - FADE_DELAY,
        delayMillis = FADE_DELAY,
        easing = CubicBezierEasing(0.2f, 0f, 0f, 1f),
    )

    /** The whole timeline, fast at first: the page underneath comes most of its way while the finger is down. */
    fun <T> comeIn(): TweenSpec<T> = tween(MILLIS, easing = CubicBezierEasing(0.2f, 0.6f, 0.4f, 1f))

    private const val FADE_DELAY = 145
}
