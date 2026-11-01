package io.github.expressivevulcan.ui.calendar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import java.time.LocalDate
import java.time.YearMonth

private const val OPEN_POINT = 0.5f

/** Hoisted, because the calendar composes in the overlay and would lose anything it kept itself. */
@Stable
class CalendarState(initial: LocalDate) {
    var selected by mutableStateOf(initial)
        private set

    var shownMonth by mutableStateOf(YearMonth.from(initial))
        private set

    /** 0 is the week line and 1 is the whole month. One value drives the entire morph. */
    internal val expansion = Animatable(0f)

    // Derived, so a drag rebuilds nothing until it crosses the halfway point.
    val isOpen: Boolean by derivedStateOf { expansion.targetValue >= OPEN_POINT }

    fun select(date: LocalDate) {
        selected = date
        shownMonth = YearMonth.from(date)
    }

    internal fun showMonth(month: YearMonth) {
        shownMonth = month
    }

    internal suspend fun drag(fraction: Float) = expansion.snapTo(fraction.coerceIn(0f, 1f))

    internal suspend fun settle(open: Boolean, spec: AnimationSpec<Float>, velocity: Float = 0f) {
        if (!open) shownMonth = YearMonth.from(selected)
        expansion.animateTo(if (open) 1f else 0f, spec, velocity)
    }

    internal suspend fun close(spec: AnimationSpec<Float>) = settle(open = false, spec)

    companion object {
        val Saver = Saver<CalendarState, String>(
            save = { it.selected.toString() },
            restore = { CalendarState(LocalDate.parse(it)) },
        )
    }
}

@Composable
fun rememberCalendarState(initial: LocalDate): CalendarState =
    rememberSaveable(saver = CalendarState.Saver) { CalendarState(initial) }
