package io.github.expressivevulcan.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import io.github.expressivevulcan.R
import io.github.expressivevulcan.ui.theme.AppSpring
import io.github.expressivevulcan.ui.theme.fine
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

private val RailInset = 6.dp
private val IconRailWidth = 62.dp
private val LabelRailWidth = 208.dp
private val EndSize = 48.dp
private val TallestTab = 54.dp
private val ShortestTab = 36.dp
/** What stays between the tabs and the account above them, and the refresh below. */
private val RailGap = 4.dp
private const val HELD_GROWTH = 0.06f

@Composable
fun navRailWidth(): Dp = if (railHasLabels()) LabelRailWidth else IconRailWidth

/**
 * The floating tab bar of a wide window, stood on its end, with the account above the tabs and the refresh under
 * them. The indicator is the pill's: it springs between tabs, stretches on the way and can be dragged along the bar.
 *
 * [more] is the page open from the More button, if one is. [account] is the avatar, with the name beside it when the
 * rail has labels.
 */
@Composable
internal fun NavRail(
    items: List<NavPillItem>,
    selectedIndex: Int?,
    onSelect: (Int) -> Unit,
    more: NavPillItem?,
    moreLabel: String,
    moreUnread: Int,
    onMore: (Rect) -> Unit,
    onHoldMore: (Rect) -> Unit,
    moreModifier: Modifier,
    @DrawableRes actionIcon: Int,
    actionLabel: String,
    onAction: () -> Unit,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    account: @Composable () -> Unit,
) {
    val labelled = railHasLabels()
    GlassSurface(hazeState, RoundedCornerShape(IconRailWidth / 2), modifier.width(navRailWidth()).fillMaxHeight()) {
        BoxWithConstraints(Modifier.padding(RailInset)) {
            val room = maxHeight - (EndSize + RailGap) * 2
            val tab = (room / (items.size + 1)).coerceIn(ShortestTab, TallestTab)
            Column(Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.height(EndSize)) { account() }
                Spacer(Modifier.weight(1f))
                RailTabs(items, selectedIndex, onSelect, tab, labelled)
                MoreTab(more, moreLabel, moreUnread, onMore, onHoldMore, labelled, moreModifier.height(tab))
                Spacer(Modifier.weight(1f))
                val source = remember { MutableInteractionSource() }
                RailRow(
                    icon = actionIcon,
                    label = actionLabel,
                    labelled = labelled,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.height(EndSize).pressScale(source).clip(CircleShape)
                        .clickable(source, null, role = Role.Button, onClick = onAction),
                )
            }
        }
    }
}

@Composable
private fun RailTabs(items: List<NavPillItem>, selectedIndex: Int?, onSelect: (Int) -> Unit, height: Dp, labelled: Boolean) {
    var lastSelected by remember { mutableIntStateOf(selectedIndex ?: 0) }
    if (selectedIndex != null) lastSelected = selectedIndex
    val haptics = LocalHapticFeedback.current
    val select by rememberUpdatedState(onSelect)
    var dragged by remember { mutableStateOf<Float?>(null) }
    val active = dragged?.roundToInt() ?: selectedIndex
    val position by animateFloatAsState(dragged ?: lastSelected.toFloat(),
        if (dragged != null) AppSpring.chase() else AppSpring.indicator<Float>().fine())
    val held by animateFloatAsState(if (dragged != null) 1f else 0f, AppSpring.pop())
    val selection by animateFloatAsState(if (active != null) 1f else 0f, AppSpring.nav())
    Box(
        Modifier.testTag("tab_bar").fillMaxWidth().pointerInput(items.size) {
            val last = items.lastIndex.toFloat()
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val step = size.height.toFloat() / items.size
                val grip = (position - (down.position.y / step - .5f)).takeIf { selection > .5f && abs(it) < .5f } ?: 0f
                fun move(y: Float) {
                    val next = (y / step - .5f + grip).coerceIn(0f, last)
                    if (dragged != null && dragged?.roundToInt() != next.roundToInt()) {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                    dragged = next
                }
                try {
                    val start = awaitVerticalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() } ?: return@awaitEachGesture
                    move(start.position.y)
                    val finished = verticalDrag(start.id) { change ->
                        change.consume()
                        move(change.position.y)
                    }
                    if (finished) dragged?.let { select(it.roundToInt()) }
                } finally {
                    dragged = null
                }
            }
        },
    ) {
        Box(
            Modifier.fillMaxWidth().height(height).graphicsLayer {
                val last = items.lastIndex.toFloat()
                val inside = position.coerceIn(0f, last)
                val part = inside - floor(inside)
                val travel = 4f * part * (1f - part)
                translationY = inside * size.height
                alpha = selection.coerceIn(0f, 1f)
                // Long on the way between two tabs, and pressed into the end of the bar when the spring goes past it.
                val past = position - inside
                scaleY = (1f + .14f * travel + HELD_GROWTH * held) * (1f - abs(past).coerceAtMost(.4f))
                scaleX = 1f - .07f * travel + HELD_GROWTH * held
                transformOrigin = TransformOrigin(.5f, if (past > 0f) 1f else if (past < 0f) 0f else .5f)
            }.clip(CircleShape).glassIndicator(),
        )
        Column {
            items.forEachIndexed { index, item ->
                val chosen = index == active
                RailRow(
                    icon = if (chosen) item.selectedIcon else item.icon,
                    label = item.label,
                    labelled = labelled,
                    color = railInk(chosen),
                    unread = item.unread,
                    chosen = chosen,
                    modifier = Modifier.height(height).clip(CircleShape)
                        .clickable(role = Role.Tab) { onSelect(index) }
                        .semantics { selected = index == selectedIndex },
                )
            }
        }
    }
}

@Composable
private fun MoreTab(
    open: NavPillItem?,
    label: String,
    unread: Int,
    onClick: (Rect) -> Unit,
    onHold: (Rect) -> Unit,
    labelled: Boolean,
    modifier: Modifier,
) {
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val shown by animateFloatAsState(if (open != null) 1f else 0f, AppSpring.nav())
    Box(modifier.fillMaxWidth().onGloballyPositioned { bounds = it.boundsInRoot() }) {
        Box(Modifier.matchParentSize().graphicsLayer { alpha = shown.coerceIn(0f, 1f) }.clip(CircleShape).glassIndicator())
        RailRow(
            icon = open?.selectedIcon ?: R.drawable.ic_more_horiz,
            label = open?.label ?: stringResource(R.string.nav_more),
            labelled = labelled,
            color = railInk(open != null),
            unread = unread,
            description = label,
            chosen = open != null,
            modifier = Modifier.fillMaxHeight().clip(CircleShape)
                .combinedClickable(role = Role.Button, onLongClick = { onHold(bounds) }) { onClick(bounds) },
        )
    }
}

@Composable
private fun railInk(chosen: Boolean): Color {
    val scheme = MaterialTheme.colorScheme
    val ink by animateColorAsState(if (chosen) scheme.onPrimary else scheme.onSurfaceVariant, MaterialTheme.motionScheme.defaultEffectsSpec())
    return ink
}

/** An icon in the middle of the rail, or with [label] beside it. */
@Composable
private fun RailRow(
    @DrawableRes icon: Int,
    label: String,
    labelled: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    unread: Int = 0,
    description: String = label,
    chosen: Boolean = false,
) {
    Row(
        modifier.fillMaxWidth().semantics { if (!labelled || description != label) contentDescription = description },
        horizontalArrangement = if (labelled) Arrangement.spacedBy(14.dp) else Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.padding(start = if (labelled) 14.dp else 0.dp)) {
            Icon(painterResource(icon), null, Modifier.size(24.dp), color)
            if (!labelled) RailBadge(unread, chosen, Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-6).dp))
        }
        if (labelled) {
            Text(label, Modifier.weight(1f), color = color, style = MaterialTheme.typography.labelLarge,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            RailBadge(unread, chosen, Modifier.padding(end = 14.dp))
        }
    }
}

@Composable
private fun RailBadge(unread: Int, chosen: Boolean, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    UnreadBadge(unread, modifier, color = if (chosen) scheme.onPrimary else scheme.error, ink = if (chosen) scheme.primary else scheme.onError)
}
