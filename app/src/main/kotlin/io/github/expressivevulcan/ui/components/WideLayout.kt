package io.github.expressivevulcan.ui.components

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.ui.theme.AppSpring

/** From this width a window has room for the side rail and two panes. An upright phone never does. */
private val WideFrom = 640.dp
private val LabelsFromWidth = 840.dp
private val LabelsFromHeight = 600.dp

/** The widest a page with a single column gets, so lines stay readable. */
internal val ReadingWidth = 640.dp
private val NarrowestPane = 264.dp
private val WidestPane = 420.dp
private const val FIRST_PANE_SHARE = 0.42f

/** What enters a pane rises this fraction of its height. */
private const val SWAP_RISE = 14
private const val SWAP_OUT = 70
private const val SWAP_IN = 140

/** Which part of a wide window a page fills. */
enum class PanePart { Whole, List, Detail }

/** The room a page has. [start] and [end] are what the camera cutout and a side navigation bar take of it. */
@Immutable
data class Pane(val width: Dp, val start: Dp = 0.dp, val end: Dp = 0.dp, val part: PanePart = PanePart.Whole)

/** Set by whoever splits the window. Without it a page has the whole window. */
val LocalPane = compositionLocalOf<Pane?> { null }

@Composable
fun windowSize(): DpSize {
    val size = LocalWindowInfo.current.containerSize
    return with(LocalDensity.current) { DpSize(size.width.toDp(), size.height.toDp()) }
}

@Composable
fun isWide(): Boolean = windowSize().width >= WideFrom

@Composable
internal fun railHasLabels(): Boolean = windowSize().let { it.width >= LabelsFromWidth && it.height >= LabelsFromHeight }

/** The whole window as one pane. */
@Composable
fun windowPane(): Pane {
    val insets = WindowInsets.displayCutout.union(WindowInsets.systemBars).asPaddingValues()
    val direction = LocalLayoutDirection.current
    return Pane(windowSize().width, insets.calculateStartPadding(direction), insets.calculateEndPadding(direction))
}

@Composable
fun currentPane(): Pane = LocalPane.current ?: windowPane()

/** The sides of a page: its margins, clear of the cutout, and more of them where one column would run too wide. */
@Composable
fun pageSides(top: Dp = 0.dp, bottom: Dp = 0.dp): PaddingValues {
    val pane = currentPane()
    val spare = if (pane.part == PanePart.Whole) (pane.width - pane.start - pane.end - ReadingWidth) / 2 else 0.dp
    val side = maxOf(ScreenMargin, spare)
    return PaddingValues(start = pane.start + side, end = pane.end + side, top = top, bottom = bottom)
}

/** How wide the first of two panes is, or null where there is only room for one. */
@Composable
fun firstPaneWidth(): Dp? {
    if (!isWide()) return null
    val pane = currentPane()
    return ((pane.width - pane.end) * FIRST_PANE_SHARE).coerceIn(NarrowestPane, WidestPane)
}

/**
 * What a pane shows giving way to what was picked beside it. Every second pane changes this way. The old page is
 * gone before the new one comes, because two texts in one place read as neither, and that takes a clock.
 */
internal fun paneSwap(): ContentTransform =
    (fadeIn(tween(SWAP_IN, delayMillis = SWAP_OUT)) + slideInVertically(AppSpring.view()) { it / SWAP_RISE })
        .togetherWith(fadeOut(tween(SWAP_OUT)))
