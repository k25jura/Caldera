package io.github.expressivevulcan.ui.components

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import androidx.compose.ui.util.lerp
import io.github.expressivevulcan.R

data class GlassMenuItem(
    val label: String,
    @DrawableRes val icon: Int? = null,
    val selected: Boolean = false,
    /** Replaces [icon], for a picture such as an account's avatar. */
    val leading: (@Composable () -> Unit)? = null,
    val isDivider: Boolean = false,
    val onClick: () -> Unit,
) {
    companion object {
        /** A thin line between two groups of rows. */
        val Divider = GlassMenuItem(label = "", isDivider = true, onClick = {})
    }
}

private const val CLOSED_SCALE = 0.8f
private val MenuGap = 6.dp
private val MenuMinWidth = 178.dp
private val MenuMaxWidth = 280.dp
private val LeadingSize = 28.dp
private val MenuShape = RoundedCornerShape(24.dp)
private val ItemShape = RoundedCornerShape(18.dp)

/** Right-aligned to [anchor] (left-aligned with [fromStart]), below it, or above it when it would not fit, and always on the page. */
fun menuPosition(anchor: IntRect, menu: IntSize, page: IntSize, gap: Int, margin: Int, fromStart: Boolean = false): IntOffset {
    val rightmost = (page.width - menu.width - margin).coerceAtLeast(margin)
    val below = anchor.bottom + gap
    val above = anchor.top - gap - menu.height
    return IntOffset(
        x = (if (fromStart) anchor.left else anchor.right - menu.width).coerceIn(margin, rightmost),
        y = when {
            below + menu.height <= page.height - margin -> below
            above >= margin -> above
            else -> margin
        },
    )
}

/**
 * The one frosted list, shared by navigation and dropdowns so they cannot drift apart. It stays
 * composed while closed, so it can spring shut before it leaves the overlay. With [fromStart] it grows
 * from the anchor's left edge, for an anchor at the start of the page.
 */
@Composable
fun GlassMenu(
    expanded: Boolean,
    anchor: Rect,
    onDismiss: () -> Unit,
    items: List<GlassMenuItem>,
    fromStart: Boolean = false,
) {
    val progress by animateFloatAsState(if (expanded) 1f else 0f, MaterialTheme.motionScheme.defaultSpatialSpec())
    val hazeState = LocalPageOverlay.current.hazeState

    PageOverlaySlot {
        // Registered on opening, so it is the newest handler and beats the page's own.
        if (expanded) BackHandler(onBack = onDismiss)
        if (expanded || progress > 0f) {
            if (expanded) {
                Box(Modifier.fillMaxSize().clickable(interactionSource = null, indication = null, onClick = onDismiss))
            }
            GlassSurface(
                state = hazeState,
                shape = MenuShape,
                modifier = Modifier
                    .layout { measurable, constraints ->
                        val menu = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                        val position = menuPosition(
                            anchor = anchor.roundToIntRect(),
                            menu = IntSize(menu.width, menu.height),
                            page = IntSize(constraints.maxWidth, constraints.maxHeight),
                            gap = MenuGap.roundToPx(),
                            margin = ScreenMargin.roundToPx(),
                            fromStart = fromStart,
                        )
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            menu.placeRelativeWithLayer(position) {
                                val scale = lerp(CLOSED_SCALE, 1f, progress)
                                scaleX = scale
                                scaleY = scale
                                alpha = progress.coerceIn(0f, 1f)
                                transformOrigin = TransformOrigin(if (fromStart) 0f else 1f, if (position.y < anchor.top) 1f else 0f)
                            }
                        }
                    }
                    .widthIn(min = MenuMinWidth, max = MenuMaxWidth),
            ) {
                Column(Modifier.width(IntrinsicSize.Max).padding(6.dp).widthIn(min = MenuMinWidth - 12.dp)) {
                    items.forEach { item ->
                        if (item.isDivider) {
                            HorizontalDivider(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
                            return@forEach
                        }
                        MenuRow(
                            item = item,
                            onClick = {
                                item.onClick()
                                onDismiss()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuRow(item: GlassMenuItem, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(ItemShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        if (item.leading != null || item.icon != null) {
            Box(Modifier.size(LeadingSize), contentAlignment = Alignment.Center) {
                item.leading?.invoke() ?: item.icon?.let { Icon(painterResource(it), null, Modifier.size(24.dp), scheme.primary) }
            }
        }
        Text(
            text = item.label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (item.selected) scheme.primary else scheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (item.selected) {
            Icon(painterResource(R.drawable.ic_check), null, Modifier.size(20.dp), scheme.primary)
        }
    }
}
