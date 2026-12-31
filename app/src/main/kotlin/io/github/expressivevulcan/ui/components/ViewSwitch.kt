package io.github.expressivevulcan.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.ui.theme.AppSpring
import io.github.expressivevulcan.ui.theme.fine
import kotlin.math.abs

private val SwitchHeight = 44.dp

/**
 * The gap between a switch and the content under it, the same as under the page title. It sits outside
 * the content's clip, so rows scrolled up are cut off here rather than running up to the switch.
 */
val ViewSwitchGap = 8.dp

private val SwitchInset = 3.dp

/**
 * A [switch] floating over [content], which is told how far down to start: the switch's measured bottom and
 * [ViewSwitchGap]. Measured rather than fixed, because large text makes the switch taller. Both are laid out
 * in one pass, so the content never starts in the wrong place for a frame. The switch is placed last, on top.
 */
@Composable
fun FloatingViewSwitch(switch: @Composable () -> Unit, modifier: Modifier = Modifier, content: @Composable (top: Dp) -> Unit) {
    SubcomposeLayout(modifier) { constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val switches = subcompose("switch", switch).map { it.measure(loose) }
        val top = (switches.maxOfOrNull { it.height } ?: 0).toDp() + ViewSwitchGap
        val contents = subcompose("content") { content(top) }.map { it.measure(constraints) }
        val width = (contents + switches).maxOfOrNull { it.width } ?: constraints.minWidth
        val height = (contents + switches).maxOfOrNull { it.height } ?: constraints.minHeight
        layout(width.coerceIn(constraints.minWidth, constraints.maxWidth), height.coerceIn(constraints.minHeight, constraints.maxHeight)) {
            contents.forEach { it.place(0, 0) }
            switches.forEach { it.place(0, 0) }
        }
    }
}

/** Options share the width. The pill moves in the draw phase, so sliding it rebuilds nothing. */
@Composable
fun ViewSwitch(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val motion = MaterialTheme.motionScheme
    val scheme = MaterialTheme.colorScheme
    val position by animateFloatAsState(selected.toFloat(), AppSpring.indicator())

    Box(
        modifier
            .testTag("view_switch")
            .fillMaxWidth()
            .heightIn(min = SwitchHeight)
            .clip(CircleShape)
            .background(scheme.surfaceContainerHigh)
            .padding(SwitchInset),
    ) {
        Box(Modifier.matchParentSize()) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(1f / options.size)
                    .graphicsLayer {
                        // Past the first or last option it presses into the end of the track and springs back.
                        val last = options.lastIndex.toFloat()
                        val inside = position.coerceIn(0f, last)
                        translationX = size.width * inside
                        scaleX = 1f - abs(position - inside).coerceAtMost(0.4f)
                        transformOrigin = TransformOrigin(if (position > last) 1f else 0f, 0.5f)
                    }
                    .clip(CircleShape)
                    .background(scheme.primary),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            options.forEachIndexed { index, label ->
                val color by animateColorAsState(
                    targetValue = if (index == selected) scheme.onPrimary else scheme.onSurfaceVariant,
                    animationSpec = motion.defaultEffectsSpec(),
                )
                Text(
                    text = label,
                    color = color,
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .testTag("view_switch_$index")
                        .weight(1f)
                        .selectable(
                            selected = index == selected,
                            interactionSource = null,
                            indication = null,
                            role = Role.Tab,
                            onClick = { onSelect(index) },
                        )
                        .padding(horizontal = 8.dp, vertical = 9.dp),
                )
            }
        }
    }
}

/** Views slide by the full width, the way the pill moved. Each keeps its state while it's away. */
@Composable
fun ViewSwitchContent(selected: Int, modifier: Modifier = Modifier, content: @Composable (Int) -> Unit) {
    val views = rememberSaveableStateHolder()
    // The same spring as the slide, so overlay content leaves in step with its view.
    val position by animateFloatAsState(selected.toFloat(), AppSpring.view<Float>().fine())
    AnimatedContent(
        targetState = selected,
        // Both views move on one spring, so they stay side by side through the bounce.
        modifier = modifier.clipToBounds(),
        transitionSpec = {
            val direction = if (targetState > initialState) 1 else -1
            slideInHorizontally(AppSpring.view()) { it * direction }
                .togetherWith(slideOutHorizontally(AppSpring.view()) { -it * direction })
        },
        label = "view",
    ) { view ->
        views.SaveableStateProvider(view) {
            CompositionLocalProvider(LocalPageOffset provides { view - position }) { content(view) }
        }
    }
}
