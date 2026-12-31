package io.github.expressivevulcan.ui.grades

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import io.github.expressivevulcan.ui.components.ViewSwitchGap
import kotlin.math.max
import kotlin.math.roundToInt

private val BarHeight = 44.dp
private val HeaderInset = 6.dp
private val SwitchGap = 10.dp
private val BarGap = 10.dp
private const val VALUE_SCALE = 0.44f
private const val TITLE_SCALE = 0.8f
/** The note is gone this far into the fold, before the average reaches its place. */
private const val NOTE_GONE = 0.45f

/** What the header last measured, read by the placement and drawing that follow in the same frame. */
private class HeaderSize {
    var full = 0
    var fold = 0
}

/** How far a list has scrolled, up to [limit]. Its first row stays laid out under the header, so its offset tells. */
private fun LazyListState.scrolled(limit: Int): Float {
    val info = layoutInfo
    val first = info.visibleItemsInfo.firstOrNull { it.index == 0 }
    return when {
        first != null -> (-first.offset).coerceIn(0, limit).toFloat()
        info.totalItemsCount == 0 -> 0f
        else -> limit.toFloat()
    }
}

/**
 * The average over a list. It scrolls up with the list at first, folds into one line with the average still on
 * it, and stays there. It follows the list's own position rather than the finger, so a term too short to
 * scroll always shows it whole. Folding only moves what is already measured.
 *
 * [lists] holds the two views' lists, and [view] slides from one's position to the other's as they switch.
 */
@Composable
internal fun StickyAverage(
    title: String,
    value: String?,
    note: String,
    lists: List<LazyListState>,
    view: () -> Float,
    scrollable: LazyListState,
    trailing: @Composable () -> Unit,
    switch: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    headerModifier: Modifier = Modifier,
    content: @Composable (top: Dp, covered: Dp) -> Unit,
) {
    SubcomposeLayout(modifier) { constraints ->
        val size = HeaderSize()
        fun folded(): Float {
            val at = view().coerceIn(0f, 1f)
            return lerp(lists[0].scrolled(size.fold), lists[1].scrolled(size.fold), at)
        }
        val header = subcompose("header") {
            Header(title, value, note, size, ::folded, scrollable, trailing, switch, headerModifier)
        }.map { it.measure(constraints.copy(minHeight = 0)) }
        val gap = ViewSwitchGap.roundToPx()
        val top = size.full + gap
        val pages = subcompose("content") {
            // Rows stop at the header's edge, wherever it is, instead of running under its text.
            Box(Modifier.drawWithContent { clipRect(top = top - folded()) { this@drawWithContent.drawContent() } }) {
                content(top.toDp(), (top - size.fold).toDp())
            }
        }.map { it.measure(constraints) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            pages.forEach { it.place(0, 0) }
            header.forEach { it.place(0, 0) }
        }
    }
}

@Composable
private fun Header(
    title: String,
    value: String?,
    note: String,
    size: HeaderSize,
    folded: () -> Float,
    list: LazyListState,
    trailing: @Composable () -> Unit,
    switch: @Composable () -> Unit,
    modifier: Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Layout(
        modifier = modifier.fillMaxWidth(),
        content = {
            // Under the text, so a drag that starts on the header scrolls the list like one that starts on a row.
            Box(Modifier.scrollable(list, Orientation.Vertical, reverseDirection = true))
            Text(title, style = MaterialTheme.typography.titleLarge, color = scheme.primary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(note, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            Text(value.orEmpty(), style = MaterialTheme.typography.displayLarge, color = scheme.onSurface, maxLines = 1)
            Box { trailing() }
            Box { switch() }
        },
    ) { measurables, constraints ->
        val inset = HeaderInset.roundToPx()
        val gap = BarGap.roundToPx()
        val room = constraints.maxWidth - inset
        val loose = Constraints(maxWidth = room)
        val picker = measurables[4].measure(loose)
        val number = measurables[3].measure(loose)
        val beside = if (value == null) 0 else (number.width * VALUE_SCALE).roundToInt() + gap
        val heading = measurables[1].measure(Constraints(maxWidth = (room - picker.width - gap - beside).coerceAtLeast(0)))
        val hint = measurables[2].measure(loose)
        val pill = measurables[5].measure(Constraints.fixedWidth(constraints.maxWidth))

        val line = max(heading.height, picker.height)
        val bar = maxOf(BarHeight.roundToPx(), picker.height, (heading.height * TITLE_SCALE).roundToInt())
        val open = maxOf(bar, line + hint.height + if (value == null) 0 else number.height)
        val fold = open - bar
        val full = open + SwitchGap.roundToPx() + pill.height
        size.full = full
        size.fold = fold
        val backdrop = measurables[0].measure(Constraints.fixed(constraints.maxWidth, full))

        layout(constraints.maxWidth, full) {
            val moved = folded()
            val part = if (fold == 0) 0f else moved / fold
            fun centred(height: Float) = (bar - height) / 2f
            backdrop.place(0, -moved.roundToInt())
            hint.placeWithLayer(inset, line - moved.roundToInt() / 2) { alpha = (1f - part / NOTE_GONE).coerceIn(0f, 1f) }
            if (value != null) {
                val y = lerp((open - number.height).toFloat(), centred(number.height * VALUE_SCALE), part)
                number.placeWithLayer(inset, y.roundToInt()) {
                    val scale = lerp(1f, VALUE_SCALE, part)
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0f, 0f)
                }
            }
            val titleY = lerp((line - heading.height) / 2f, centred(heading.height * TITLE_SCALE), part)
            heading.placeWithLayer(inset + (beside * part).roundToInt(), titleY.roundToInt()) {
                val scale = lerp(1f, TITLE_SCALE, part)
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0f)
            }
            picker.place(constraints.maxWidth - picker.width, lerp((line - picker.height) / 2f, centred(picker.height.toFloat()), part).roundToInt())
            pill.place(0, (full - pill.height - moved).roundToInt())
        }
    }
}
