package io.github.expressivevulcan.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.ui.theme.AppSpring

private const val HALF_LUMINANCE = 0.5f
private val OpenGap = 9.dp

/** A darker step than the rows around it, in either theme, so the open subject stands apart from them. */
@Composable
private fun openCardColor(): Color {
    val scheme = MaterialTheme.colorScheme
    return if (scheme.surface.luminance() > HALF_LUMINANCE) scheme.surfaceContainerHighest else scheme.surfaceContainerLow
}

/**
 * One container for a row and what it opens, which grows as the content below its [header] comes in.
 * Open, it lifts apart from the rows around it and rounds all four corners.
 */
@Composable
internal fun ExpandingCard(
    position: RowPosition,
    open: Boolean,
    modifier: Modifier = Modifier,
    /** Shown in the pane beside the list. */
    picked: Boolean = false,
    header: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val motion = MaterialTheme.motionScheme
    val shown = if (open) RowPosition.Only else position
    val top by animateDpAsState(topCorner(shown), AppSpring.pop())
    val bottom by animateDpAsState(bottomCorner(shown), AppSpring.pop())
    val gap by animateDpAsState(if (open) OpenGap else 0.dp, AppSpring.pop())
    val rest = rowFill(picked)
    val color by animateColorAsState(if (open) openCardColor() else rest, motion.defaultEffectsSpec())
    Column(
        modifier
            .padding(vertical = gap.coerceAtLeast(0.dp))
            .clip(RoundedCornerShape(top.coerceAtLeast(0.dp), top.coerceAtLeast(0.dp), bottom.coerceAtLeast(0.dp), bottom.coerceAtLeast(0.dp)))
            .drawBehind { drawRect(color) },
    ) {
        header()
        AnimatedVisibility(
            visible = open,
            enter = expandVertically(AppSpring.view()) + fadeIn(motion.defaultEffectsSpec()),
            exit = shrinkVertically(AppSpring.popAway()) + fadeOut(motion.fastEffectsSpec()),
        ) {
            Column { content() }
        }
    }
}

@Composable
internal fun CardDivider() {
    HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = MaterialTheme.colorScheme.outlineVariant)
}
