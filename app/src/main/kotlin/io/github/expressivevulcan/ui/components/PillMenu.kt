package io.github.expressivevulcan.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.expressivevulcan.R
import io.github.expressivevulcan.ui.theme.AppSpring
import kotlin.math.roundToInt

private const val FAN_DAMPING = 0.62f
private const val FAN_STIFFNESS = 520f
private const val FAN_LAG = 0.16f
private const val HOVER_LIFT = 0.05f

/** Float above the actual bar so neither the menu nor the close pill is clipped by the bar. */
@Composable
internal fun PillMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    items: List<GlassMenuItem>,
    fromStart: Boolean = false,
    width: Dp = 62.dp,
    height: Dp = 62.dp,
    drag: MenuDrag? = null,
    /** A button on a side rail, which the rows open beside instead of above. */
    beside: Rect? = null,
) {
    val progress by animateFloatAsState(if (expanded) 1f else 0f, MaterialTheme.motionScheme.defaultSpatialSpec())
    val haze = LocalPageOverlay.current.hazeState
    PageOverlaySlot {
        if (expanded) BackHandler(onBack = onDismiss)
        if (!expanded && progress <= .001f) return@PageOverlaySlot
        val colors = MaterialTheme.colorScheme
        val side = if (fromStart) Alignment.Start else Alignment.End
        Box(Modifier.fillMaxSize().zIndex(2f), contentAlignment = if (fromStart) Alignment.BottomStart else Alignment.BottomEnd) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = progress.coerceIn(0f, 1f) }
                .background(colors.scrim.copy(alpha = .46f))
                .clickable(interactionSource = null, indication = null, onClick = onDismiss))
            val close: @Composable (Modifier) -> Unit = { place ->
                GlassActionButton(onDismiss, place.width(width).height(height).graphicsLayer {
                    alpha = progress.coerceIn(0f, 1f)
                    scaleX = .8f + .2f * progress
                    scaleY = .8f + .2f * progress
                }, padding = PaddingValues(0.dp)) {
                    Icon(painterResource(R.drawable.ic_close), stringResource(R.string.action_back),
                        Modifier.graphicsLayer { rotationZ = (progress - 1f) * 90f })
                }
            }
            if (beside != null) close(Modifier.align(Alignment.TopStart).offset {
                // Where the button's icon is, which is at its start when it has a label.
                val icon = if (beside.width > beside.height * 2) beside.left + 26.dp.toPx() else beside.center.x
                IntOffset((icon - width.toPx() / 2).roundToInt(), (beside.center.y - height.toPx() / 2).roundToInt())
            })
            Column(Modifier.then(if (beside != null) Modifier.besideButton(beside) else Modifier.fillMaxWidth())
                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Vertical))
                .padding(if (beside != null) PaddingValues(0.dp) else pageSides(top = 12.dp, bottom = 12.dp)),
                horizontalAlignment = side, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState(), reverseScrolling = true)
                    // Room for the rows at the ends to fly past their places without being cut.
                    .padding(if (beside != null) PaddingValues(vertical = 28.dp) else PaddingValues(top = 28.dp)),
                    horizontalAlignment = side, verticalArrangement = Arrangement.spacedBy(if (beside != null) 5.dp else 7.dp)) {
                    val options = items.filterNot { it.isDivider }
                    CompositionLocalProvider(LocalGlassTransparency provides LocalGlassTransparency.current.coerceAtMost(.48f)) {
                        options.forEachIndexed { index, item ->
                            val choose = { if (expanded) { onDismiss(); item.onClick() } }
                            val hovered = drag?.hovered == index
                            val active = hovered || item.selected
                            val distance = options.size - index
                            val target = Modifier.menuTarget(drag, index, choose)
                            // Each row rides its own spring, softer the further it has to fly, so they fan out and land in turn.
                            val fan = remember { Animatable(0f) }
                            LaunchedEffect(expanded) {
                                if (expanded) fan.animateTo(1f, spring(FAN_DAMPING, FAN_STIFFNESS / (1f + FAN_LAG * (distance - 1))))
                                else fan.animateTo(0f, AppSpring.popAway())
                            }
                            val lift by animateFloatAsState(if (hovered) 1f else 0f, AppSpring.pop())
                            GlassSurface(haze, CircleShape, Modifier.graphicsLayer {
                                val p = fan.value
                                alpha = (p * 1.6f).coerceIn(0f, 1f)
                                if (beside != null) {
                                    // Out of the rail, the rows further from the button from further back.
                                    translationX = -size.width * (1 - p) * .5f
                                    translationY = size.height * (distance - options.size / 2f) * (1 - p) * .4f
                                } else {
                                    translationY = size.height * distance * (1 - p) * .66f
                                }
                                scaleX = .6f + .4f * p + HOVER_LIFT * lift
                                scaleY = .6f + .4f * p + HOVER_LIFT * lift
                                transformOrigin = TransformOrigin(if (fromStart) 0f else 1f, if (beside != null) .5f else 1f)
                            }, accent = active) {
                                Row(target.then(item.tag?.let { Modifier.testTag(it) } ?: Modifier)
                                    .semantics { selected = item.selected || hovered }
                                    .clickable(enabled = expanded, role = Role.Button, onClick = choose)
                                    .heightIn(min = if (beside != null) 44.dp else 50.dp).padding(horizontal = 18.dp, vertical = if (beside != null) 7.dp else 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    val ink = if (active) accentInk() else colors.onSurface
                                    item.icon?.let { Icon(painterResource(it), null, Modifier.size(22.dp), ink) }
                                    Text(item.label, Modifier.weight(1f, fill = false), color = ink, style = MaterialTheme.typography.titleSmall)
                                    if (item.unread) UnreadDot()
                                    item.count?.let { Text(it.toString(), color = ink, style = MaterialTheme.typography.labelLarge) }
                                }
                            }
                        }
                    }
                }
                if (beside == null) close(Modifier)
            }
        }
    }
}

/** Beside [button], in the middle of its height, moved only as far as it takes to stay on the page. */
private fun Modifier.besideButton(button: Rect): Modifier = layout { measurable, constraints ->
    val rows = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    layout(constraints.maxWidth, constraints.maxHeight) {
        val x = button.right.roundToInt() + ScreenMargin.roundToPx()
        val y = (button.center.y - rows.height / 2).roundToInt().coerceIn(0, (constraints.maxHeight - rows.height).coerceAtLeast(0))
        rows.place(x, y)
    }
}
