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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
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
import androidx.compose.ui.zIndex
import io.github.expressivevulcan.R
import io.github.expressivevulcan.ui.theme.AppSpring

data class GlassMenuItem(
    val label: String,
    @DrawableRes val icon: Int? = null,
    val selected: Boolean = false,
    /** Replaces [icon], for a picture such as an account's avatar. */
    val leading: (@Composable () -> Unit)? = null,
    val isDivider: Boolean = false,
    val unread: Boolean = false,
    val count: Int? = null,
    val tag: String? = null,
    val onClick: () -> Unit,
) {
    companion object {
        /** A thin line between two groups of rows. */
        val Divider = GlassMenuItem(label = "", isDivider = true, onClick = {})
    }
}

private const val CLOSED_SCALE = 0.6f
private const val HOVER_GROWTH = 0.025f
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
 * The floating list shared by navigation and dropdowns. It stays composed while it springs shut.
 * With [fromStart] it grows from the anchor's left edge.
 */
@Composable
internal fun GlassMenu(
    expanded: Boolean,
    anchor: Rect,
    onDismiss: () -> Unit,
    items: List<GlassMenuItem>,
    fromStart: Boolean = false,
    drag: MenuDrag? = null,
) {
    val progress by animateFloatAsState(if (expanded) 1f else 0f, if (expanded) AppSpring.pop() else AppSpring.popAway())
    val hazeState = LocalPageOverlay.current.hazeState
    PageOverlaySlot {
        // Registered on opening, so it is the newest handler and beats the page's own.
        if (expanded) BackHandler(onBack = onDismiss)
        if (expanded || progress > 0f) {
            Box(Modifier.fillMaxSize().zIndex(1f)) {
                if (expanded) {
                    Box(Modifier.fillMaxSize().clickable(interactionSource = null, indication = null, onClick = onDismiss))
                }
                GlassSurface(
                    state = hazeState,
                    shape = MenuShape,
                    modifier = Modifier
                        .layout { measurable, constraints ->
                            val margin = ScreenMargin.roundToPx()
                            val menu = measurable.measure(
                                constraints.copy(
                                    minWidth = 0,
                                    minHeight = 0,
                                    maxWidth = (constraints.maxWidth - 2 * margin).coerceAtLeast(0),
                                    maxHeight = (constraints.maxHeight - 2 * margin).coerceAtLeast(0),
                                ),
                            )
                            val position = menuPosition(
                                anchor = anchor.roundToIntRect(),
                                menu = IntSize(menu.width, menu.height),
                                page = IntSize(constraints.maxWidth, constraints.maxHeight),
                                gap = MenuGap.roundToPx(),
                                margin = margin,
                                fromStart = fromStart,
                            )
                            layout(constraints.maxWidth, constraints.maxHeight) {
                                menu.placeWithLayer(position) {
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
                    Column(
                        Modifier
                            .width(IntrinsicSize.Max)
                            .verticalScroll(rememberScrollState())
                            .padding(6.dp)
                            .widthIn(min = MenuMinWidth - 12.dp),
                    ) {
                        items.forEachIndexed { index, item ->
                            if (item.isDivider) {
                                HorizontalDivider(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
                                return@forEachIndexed
                            }
                            val choose = { onDismiss(); item.onClick() }
                            MenuRow(
                                item = item,
                                onClick = choose,
                                modifier = Modifier.menuTarget(drag, index, choose),
                                hovered = drag?.hovered == index,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuRow(item: GlassMenuItem, onClick: () -> Unit, modifier: Modifier = Modifier, hovered: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    // Everything on the row changes ink with its fill. Not the primary pair, which would hide an avatar on it.
    val lift by animateFloatAsState(if (hovered) 1f else 0f, AppSpring.pop())
    val part = lift.coerceIn(0f, 1f)
    val accent = lerp(scheme.primary, scheme.onSecondaryContainer, part)
    val ink = lerp(if (item.selected) scheme.primary else scheme.onSurface, scheme.onSecondaryContainer, part)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = 1f + HOVER_GROWTH * lift
                scaleY = 1f + HOVER_GROWTH * lift
            }
            .clip(ItemShape)
            .drawBehind { drawRect(scheme.secondaryContainer, alpha = part) }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        if (item.leading != null) {
            CompositionLocalProvider(LocalContentColor provides accent) {
                Box(Modifier.size(LeadingSize), contentAlignment = Alignment.Center) { item.leading.invoke() }
            }
        } else {
            item.icon?.let { Icon(painterResource(it), null, Modifier.size(24.dp), accent) }
        }
        Text(
            text = item.label,
            style = MaterialTheme.typography.bodyLarge,
            color = ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        item.count?.let { Text(it.toString(), color = ink, style = MaterialTheme.typography.labelLarge) }
        if (item.unread) UnreadDot(color = scheme.error)
        if (item.selected) {
            Icon(painterResource(R.drawable.ic_check), null, Modifier.size(20.dp), accent)
        }
    }
}
