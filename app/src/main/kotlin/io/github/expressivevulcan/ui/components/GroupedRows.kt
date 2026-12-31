package io.github.expressivevulcan.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R

enum class RowPosition { Only, First, Middle, Last }

fun rowPosition(index: Int, count: Int): RowPosition = when {
    count == 1 -> RowPosition.Only
    index == 0 -> RowPosition.First
    index == count - 1 -> RowPosition.Last
    else -> RowPosition.Middle
}

private val OuterCorner = 24.dp
private val InnerCorner = 7.dp
private const val PRESSED_SCALE = 0.97f
private const val CLOSED_ARROW = 90f
private const val OPEN_ARROW = 270f

/** What a row shows after its trailing content. */
sealed interface RowIndicator {
    /** A `›` when the row can be tapped, nothing when it cannot. */
    data object Auto : RowIndicator

    data object None : RowIndicator

    /** An arrow that points down when closed and up when [open]. */
    data class Expand(val open: Boolean) : RowIndicator
}

fun rowShape(position: RowPosition): Shape =
    RoundedCornerShape(topCorner(position), topCorner(position), bottomCorner(position), bottomCorner(position))

fun topCorner(position: RowPosition): Dp =
    if (position == RowPosition.Only || position == RowPosition.First) OuterCorner else InnerCorner

fun bottomCorner(position: RowPosition): Dp =
    if (position == RowPosition.Only || position == RowPosition.Last) OuterCorner else InnerCorner

/** Stacks rows with the tiny gap that makes a group read as one piece. */
@Composable
fun RowGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp), content = content)
}

/** Scales its target down while [source] is pressed, on the theme's spring. */
@Composable
fun Modifier.pressScale(source: MutableInteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) PRESSED_SCALE else 1f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** The fill of a row, and of the one whose page is open in the pane beside the list. Icons and arrows read on both. */
@Composable
internal fun rowFill(picked: Boolean): Color =
    if (picked) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh

@Composable
internal fun pickedInk(picked: Boolean): Color =
    if (picked) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface

/** The same lift an unread mail has in its list. */
private const val UNREAD_TINT = 0.105f

@Composable
fun GroupRow(
    position: RowPosition,
    onClick: (() -> Unit)?,
    title: String,
    modifier: Modifier = Modifier,
    leading: @Composable (() -> Unit)? = null,
    subtitle: String? = null,
    statusLine: String? = null,
    titleDecoration: TextDecoration? = null,
    titleMaxLines: Int = 2,
    trailing: @Composable (() -> Unit)? = null,
    indicator: RowIndicator = RowIndicator.Auto,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    statusColor: Color = MaterialTheme.colorScheme.error,
    detailColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    unread: Boolean = false,
) {
    val source = remember { MutableInteractionSource() }
    val shape = rowShape(position)
    val expandState = (indicator as? RowIndicator.Expand)
        ?.let { stringResource(if (it.open) R.string.row_expanded else R.string.row_collapsed) }
        .orEmpty()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .pressScale(source)
            .fillMaxWidth()
            .heightIn(min = 66.dp)
            .clip(shape)
            .background(if (unread && containerColor.isSpecified && containerColor.alpha == 1f) lerp(containerColor, MaterialTheme.colorScheme.primary, UNREAD_TINT) else containerColor)
            .then(if (onClick != null) Modifier.clickable(source, null, onClick = onClick) else Modifier)
            .then(
                if (indicator is RowIndicator.Expand) {
                    Modifier.semantics { stateDescription = expandState }
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = titleColor,
                textDecoration = titleDecoration,
                maxLines = titleMaxLines,
                overflow = TextOverflow.Ellipsis,
            )
            subtitle?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = detailColor)
            }
            statusLine?.let {
                Text(it, style = MaterialTheme.typography.labelMedium, color = statusColor)
            }
        }
        trailing?.invoke()
        if (unread) UnreadDot()
        when (indicator) {
            RowIndicator.Auto -> if (onClick != null) IndicatorArrow(0f, detailColor)
            RowIndicator.None -> Unit
            is RowIndicator.Expand -> IndicatorArrow(if (indicator.open) OPEN_ARROW else CLOSED_ARROW, detailColor)
        }
    }
}

@Composable
private fun IndicatorArrow(degrees: Float, color: Color) {
    val rotation by animateFloatAsState(degrees, MaterialTheme.motionScheme.fastSpatialSpec())
    Icon(
        painter = painterResource(R.drawable.ic_chevron_right),
        contentDescription = null,
        tint = color,
        modifier = Modifier.size(20.dp).rotate(rotation),
    )
}
