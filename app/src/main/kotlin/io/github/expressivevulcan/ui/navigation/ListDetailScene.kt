package io.github.expressivevulcan.ui.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.res.stringResource
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.scene.SceneStrategyScope
import io.github.expressivevulcan.ui.components.EmptyState
import io.github.expressivevulcan.ui.components.LocalPane
import io.github.expressivevulcan.ui.components.Pane
import io.github.expressivevulcan.ui.components.PanePart
import io.github.expressivevulcan.ui.components.firstPaneWidth
import io.github.expressivevulcan.ui.components.paneSwap
import io.github.expressivevulcan.ui.components.windowPane

private const val LIST = "pane_list"
private const val DETAIL = "pane_detail"

/** What stands beside a list until something on it is opened. */
internal class PaneHint(@param:StringRes val text: Int, @param:DrawableRes val icon: Int)

/** Marks a page that keeps its place beside the pages opened from it. */
internal fun listPane(hint: PaneHint): Map<String, Any> = mapOf(LIST to hint)

/** Marks a page that opens beside the list under it. Reached from anywhere else, it has the window to itself. */
internal fun detailPane(): Map<String, Any> = mapOf(DETAIL to true)

/** In a [wide] window, shows a list and the page opened from it side by side. */
internal class ListDetailStrategy<T : Any>(private val wide: Boolean, private val motion: StackMotion) : SceneStrategy<T> {
    override fun SceneStrategyScope<T>.calculateScene(entries: List<NavEntry<T>>): Scene<T>? {
        if (!wide) return null
        val last = entries.lastOrNull() ?: return null
        val under = entries.getOrNull(entries.size - 2)
        return when {
            LIST in last.metadata -> ListDetailScene(last, null, entries.dropLast(1), motion)
            DETAIL in last.metadata && under != null && LIST in under.metadata -> ListDetailScene(under, last, entries.dropLast(1), motion)
            else -> null
        }
    }
}

/** Keyed by its list alone, so opening another page beside it changes that pane and not the whole scene. */
private data class ListDetailScene<T : Any>(
    val list: NavEntry<T>,
    val detail: NavEntry<T>?,
    override val previousEntries: List<NavEntry<T>>,
    val motion: StackMotion,
) : Scene<T> {
    override val key: Any = list.contentKey
    override val entries: List<NavEntry<T>> = listOfNotNull(list, detail)
    // The scene moves as its list does, whatever is open beside it.
    override val metadata: Map<String, Any> = list.metadata
    override val content: @Composable () -> Unit = { LeavingPage(motion) { Panes() } }

    @Composable
    private fun Panes() {
        val window = windowPane()
        val width = window.start + (firstPaneWidth() ?: window.width)
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.width(width).fillMaxHeight().clipToBounds()) {
                CompositionLocalProvider(LocalPane provides Pane(width, start = window.start, part = PanePart.List)) { list.Content() }
            }
            CompositionLocalProvider(LocalPane provides Pane(window.width - width, end = window.end, part = PanePart.Detail)) {
                AnimatedContent(
                    targetState = detail,
                    modifier = Modifier.weight(1f).fillMaxHeight().clipToBounds(),
                    transitionSpec = { paneSwap() },
                    contentKey = { it?.contentKey },
                    label = "detail pane",
                ) { shown ->
                    if (shown != null) shown.Content() else (list.metadata[LIST] as? PaneHint)?.let { hint ->
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { EmptyState(stringResource(hint.text), hint.icon) }
                    }
                }
            }
        }
    }
}

/**
 * Opens [detail] from the page [list]. Where both show at once, it takes the place of the page open beside it.
 * Anything else on top means the tap came from a page on its way out.
 */
internal fun <T> MutableList<T>.openBeside(list: T, detail: T, wide: Boolean) {
    when {
        lastOrNull() == list -> add(detail)
        wide && lastOrNull() != detail && getOrNull(size - 2) == list -> this[lastIndex] = detail
    }
}

/** Closes the page [list] and whatever is open beside it. */
internal fun <T> MutableList<T>.closeList(list: T) {
    val at = lastIndexOf(list)
    if (at > 0 && at >= size - 2) while (size > at) removeAt(lastIndex)
}
