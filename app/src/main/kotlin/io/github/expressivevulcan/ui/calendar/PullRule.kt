package io.github.expressivevulcan.ui.calendar

import kotlin.math.exp
import kotlin.math.tanh

private const val OPEN_SHARE = 0.9f

/**
 * Where a folded calendar follows a finger [drag] below its handle: one to one at first, then slower and
 * slower towards [stop], which it never passes. A pull upwards does not move it.
 */
fun resisted(drag: Float, stop: Float): Float = if (drag <= 0f) 0f else stop * (1f - exp(-drag / stop))

/** Whether letting go at [offset] springs the calendar open rather than back shut. */
fun releaseOpens(offset: Float, stop: Float): Boolean = offset >= stop * OPEN_SHARE

/** How far past the open height the sheet may bounce for an [overshoot]: near it at first, never beyond [max]. */
fun cappedOvershoot(overshoot: Float, max: Float): Float = if (overshoot <= 0f) overshoot else max * tanh(overshoot / max)
