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
    /** Switching a view in place, and rows making room. Both views share the page colour, so the small bounce shows no edge. */
    fun <T> view(): SpringSpec<T> = spring(dampingRatio = 0.8f, stiffness = 400f)

    /** The same pace with no bounce, for text that would run past its own line. */
    fun <T> still(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 450f)

    /** Something small arriving: a menu, a button changing shape, a prompt. It clearly overshoots and comes back. */
    fun <T> pop(): SpringSpec<T> = spring(dampingRatio = 0.58f, stiffness = 420f)

    /** The same leaving, which never goes past nothing. */
    fun <T> popAway(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 620f)

    /** A selection indicator landing on its place. */
    fun <T> indicator(): SpringSpec<T> = spring(dampingRatio = 0.68f, stiffness = 380f)

    /** The indicator under a finger: close behind it, with enough lag to feel like it has weight. */
    fun <T> chase(): SpringSpec<T> = spring(dampingRatio = 0.82f, stiffness = 1_100f)

    /** Labels opening and closing beside the nav indicator. */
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

    /** One tab sliding off as the next slides on. No bounce: a whole page coming back reads as a stumble. */
    fun tab(): SpringSpec<Float> = spring<Float>(dampingRatio = 1f, stiffness = 340f).fine()
}

/**
 * For a value that is a fraction of something large, such as a page's width. A spring stops once it is within
 * a hundredth of its end, which across a screen is a visible jump on the last frame.
 */
fun SpringSpec<Float>.fine(): SpringSpec<Float> = spring(dampingRatio, stiffness, visibilityThreshold = 0.0004f)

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

    /** The whole timeline, fast at first: the page underneath comes most of its way while the finger is down. */
    fun <T> comeIn(): TweenSpec<T> = tween(MILLIS, easing = CubicBezierEasing(0.2f, 0.6f, 0.4f, 1f))
}
