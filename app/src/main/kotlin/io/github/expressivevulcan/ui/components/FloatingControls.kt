package io.github.expressivevulcan.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import io.github.expressivevulcan.R
import io.github.expressivevulcan.ui.account.AccountAvatar
import io.github.expressivevulcan.ui.theme.AppSpring
import io.github.expressivevulcan.ui.theme.fine
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

data class NavPillItem(
    @DrawableRes val icon: Int,
    @DrawableRes val selectedIcon: Int,
    val label: String,
    val unread: Int = 0,
)

private const val SELECTED_WIDTH_FACTOR = 2.6f

/**
 * How open a tab is when the indicator sits at [position]: 1 on it, 0 a step away, eased in between
 * so the width settles gently instead of closing at a constant rate.
 */
internal fun tabCloseness(position: Float, index: Int): Float {
    val linear = max(0f, 1f - abs(position - index))
    return linear * linear * (3f - 2f * linear)
}

/** The position that puts the indicator's middle at [x] in a pill [width] wide: the inverse of the layout below. */
internal fun pillPosition(x: Float, width: Float, count: Int): Float =
    x * (count + SELECTED_WIDTH_FACTOR - 1) / width - SELECTED_WIDTH_FACTOR / 2

private const val HELD_GROWTH_X = 0.05f
private const val HELD_GROWTH_Y = 0.12f
private val PillHeight = 62.dp

/**
 * The floating tab bar. One spring value drives both the stretching tab and the sliding indicator,
 * so the two cannot drift apart mid-animation.
 *
 * The indicator can also be picked up: it follows a finger dragged along the bar, tabs open as it passes over
 * them, and the one it is let go on becomes the page. The page waits for the release, so passing over a tab costs nothing.
 */
@Composable
fun FloatingNavPill(
    items: List<NavPillItem>,
    selectedIndex: Int?,
    onSelect: (Int) -> Unit,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
) {
    var lastSelected by remember { mutableIntStateOf(selectedIndex ?: 0) }
    if (selectedIndex != null) lastSelected = selectedIndex
    val haptics = LocalHapticFeedback.current
    val select by rememberUpdatedState(onSelect)
    var dragged by remember { mutableStateOf<Float?>(null) }
    val active = dragged?.roundToInt() ?: selectedIndex
    val position by animateFloatAsState(dragged ?: lastSelected.toFloat(),
        if (dragged != null) AppSpring.chase() else AppSpring.indicator<Float>().fine())
    val held by animateFloatAsState(if (dragged != null) 1f else 0f, AppSpring.pop())
    // With a page from the more button open, no tab is selected: the stretch flattens out as this falls.
    val selection by animateFloatAsState(if (active != null) 1f else 0f, AppSpring.nav())
    val glass = LocalGlassEnabled.current && android.os.Build.VERSION.SDK_INT >= 31 && LocalGlassTransparency.current > 0f

    GlassSurface(hazeState, CircleShape, modifier.fillMaxWidth().height(PillHeight)) {
        Layout(
            content = {
                Box(Modifier.graphicsLayer {
                    alpha = selection.coerceIn(0f, 1f)
                    // Stretch between stops and settle at the tab's measured size.
                    if (glass) {
                        val part = position - floor(position)
                        val travel = 4f * part * (1f - part)
                        scaleX = 1f + .14f * travel
                        scaleY = 1f - .07f * travel
                    }
                    scaleX *= 1f + HELD_GROWTH_X * held
                    scaleY *= 1f + HELD_GROWTH_Y * held
                    // Past the first or last tab it presses into the end of the bar and springs back.
                    val last = items.lastIndex.toFloat()
                    val past = position - position.coerceIn(0f, last)
                    scaleX *= 1f - abs(past).coerceAtMost(.4f)
                    transformOrigin = TransformOrigin(if (past > 0f) 1f else if (past < 0f) 0f else .5f, .5f)
                }.clip(CircleShape).glassIndicator())
                items.forEachIndexed { index, item ->
                    NavPillTab(item, selected = index == active, onClick = { onSelect(index) })
                }
            },
            modifier = Modifier.padding(6.dp).pointerInput(items.size) {
                val last = items.lastIndex.toFloat()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // Picked up where it was touched. A drag from another tab calls the indicator over to the finger.
                    val touched = pillPosition(down.position.x, size.width.toFloat(), items.size)
                    val grip = (position - touched).takeIf { selection > .5f && abs(it) < SELECTED_WIDTH_FACTOR / 2 } ?: 0f
                    fun move(x: Float) {
                        val next = (pillPosition(x, size.width.toFloat(), items.size) + grip).coerceIn(0f, last)
                        if (dragged?.roundToInt() != next.roundToInt() && dragged != null) {
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                        dragged = next
                    }
                    try {
                        val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                            ?: return@awaitEachGesture
                        move(start.position.x)
                        val finished = horizontalDrag(start.id) { change ->
                            change.consume()
                            move(change.position.x)
                        }
                        if (finished) dragged?.let { select(it.roundToInt()) }
                    } finally { dragged = null }
                }
            },
        ) { measurables, constraints ->
            val width = constraints.maxWidth
            val height = constraints.maxHeight
            val count = items.size
            // The bounce past either end is drawn as a squeeze above; the tabs stay put.
            val settled = position.coerceIn(0f, count - 1f)
            val stretch = (SELECTED_WIDTH_FACTOR - 1) * selection.coerceIn(0f, 1f)
            val unit = width / (count + stretch)

            val widths = List(count) { index ->
                val closeness = tabCloseness(settled, index)
                unit * (1 + stretch * closeness)
            }
            val lefts = widths.runningFold(0f) { left, itemWidth -> left + itemWidth }

            val from = floor(settled).toInt().coerceAtMost(count - 1)
            val to = (from + 1).coerceAtMost(count - 1)
            val fraction = settled - from
            val indicatorLeft = lefts[from] + widths[from] * fraction
            val indicatorWidth = widths[from] * (1 - fraction) + widths[to] * fraction

            val indicatorPlaceable = measurables[0].measure(Constraints.fixed(indicatorWidth.roundToInt(), height))
            val tabPlaceables = widths.mapIndexed { index, itemWidth ->
                measurables[index + 1].measure(Constraints.fixed(itemWidth.roundToInt(), height))
            }
            layout(width, height) {
                indicatorPlaceable.place(indicatorLeft.roundToInt(), 0)
                tabPlaceables.forEachIndexed { index, placeable -> placeable.place(lefts[index].roundToInt(), 0) }
            }
        }
    }
}

@Composable
private fun NavPillTab(item: NavPillItem, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val color by animateColorAsState(
        targetValue = if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
        animationSpec = motion.defaultEffectsSpec(),
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .fillMaxHeight()
            .clip(CircleShape)
            .clipToBounds()
            .clickable(role = Role.Tab, onClick = onClick),
    ) {
        Box {
            Icon(
                painterResource(if (selected) item.selectedIcon else item.icon),
                contentDescription = if (selected) null else item.label,
                tint = color,
                modifier = Modifier.size(24.dp),
            )
            UnreadBadge(
                item.unread,
                Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-6).dp),
                color = if (selected) scheme.onPrimary else scheme.error,
                ink = if (selected) scheme.primary else scheme.onError,
            )
        }
        AnimatedVisibility(
            visible = selected,
            enter = fadeIn(motion.defaultEffectsSpec()) + expandHorizontally(AppSpring.nav()),
            exit = fadeOut(motion.fastEffectsSpec()) + shrinkHorizontally(AppSpring.nav()),
        ) {
            Text(
                text = item.label,
                color = color,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                modifier = Modifier.padding(start = if (item.unread > 0) 12.dp else 6.dp),
            )
        }
    }
}

/** Beside the pill, opens the pages that don't fit in it. It shows [selected] while one is open. */
@Composable
fun MoreNavButton(
    selected: NavPillItem?,
    contentDescription: String,
    onClick: (Rect) -> Unit,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    unread: Int = 0,
    onHold: ((Rect) -> Unit)? = null,
) {
    val source = remember { MutableInteractionSource() }
    val scheme = MaterialTheme.colorScheme
    var bounds by remember { mutableStateOf(Rect.Zero) }
    GlassSurface(
        hazeState,
        CircleShape,
        modifier.pressScale(source).size(PillHeight).onGloballyPositioned { bounds = it.boundsInRoot() },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(6.dp)
                .clip(CircleShape)
                .then(if (selected != null) Modifier.glassIndicator() else Modifier)
                .combinedClickable(source, null, role = Role.Button,
                    onLongClick = onHold?.let { hold -> { hold(bounds) } }) { onClick(bounds) },
        ) {
            Icon(
                painterResource(selected?.selectedIcon ?: R.drawable.ic_more_horiz),
                contentDescription,
                Modifier.size(24.dp),
                if (selected != null) scheme.onPrimary else scheme.onSurfaceVariant,
            )
            UnreadBadge(unread, Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 6.dp))
        }
    }
}

@Composable
fun GlassCircleButton(
    @DrawableRes icon: Int,
    contentDescription: String,
    onClick: () -> Unit,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
) {
    val source = remember { MutableInteractionSource() }
    GlassSurface(hazeState, CircleShape, modifier.pressScale(source).size(48.dp)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .clickable(source, null, role = Role.Button, onClick = onClick),
        ) {
            Icon(painterResource(icon), contentDescription, Modifier.size(24.dp), MaterialTheme.colorScheme.onSurface)
        }
    }
}

/** The active account's avatar: a tap opens Account, a long press opens the switcher. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AvatarButton(
    initials: String,
    picturePath: String?,
    contentDescription: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    longClickLabel: String,
    modifier: Modifier = Modifier,
) {
    val source = remember { MutableInteractionSource() }
    AccountAvatar(
        initials = initials,
        picturePath = picturePath,
        size = 48.dp,
        modifier = modifier
            .pressScale(source)
            .clip(CircleShape)
            .combinedClickable(
                interactionSource = source,
                indication = null,
                onClickLabel = contentDescription,
                onLongClickLabel = longClickLabel,
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    )
}
