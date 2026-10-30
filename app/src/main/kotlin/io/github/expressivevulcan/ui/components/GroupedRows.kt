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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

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

fun rowShape(position: RowPosition): Shape = when (position) {
    RowPosition.Only -> RoundedCornerShape(OuterCorner)
    RowPosition.First -> RoundedCornerShape(OuterCorner, OuterCorner, InnerCorner, InnerCorner)
    RowPosition.Middle -> RoundedCornerShape(InnerCorner)
    RowPosition.Last -> RoundedCornerShape(InnerCorner, InnerCorner, OuterCorner, OuterCorner)
}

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
    trailing: @Composable (() -> Unit)? = null,
) {
    val source = remember { MutableInteractionSource() }
    val shape = rowShape(position)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .pressScale(source)
            .fillMaxWidth()
            .heightIn(min = 66.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .then(if (onClick != null) Modifier.clickable(source, null, onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                textDecoration = titleDecoration,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            subtitle?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            statusLine?.let {
                Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
            }
        }
        trailing?.invoke()
    }
}
