package io.github.expressivevulcan.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.expressivevulcan.R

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
            Column(Modifier.systemBarsPadding().padding(horizontal = ScreenMargin, vertical = 12.dp),
                horizontalAlignment = side, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState(), reverseScrolling = true),
                    horizontalAlignment = side, verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    val options = items.filterNot { it.isDivider }
                    CompositionLocalProvider(LocalGlassTransparency provides LocalGlassTransparency.current.coerceAtMost(.48f)) {
                        options.forEachIndexed { index, item ->
                            val choose = { if (expanded) { onDismiss(); item.onClick() } }
                            val hovered = drag?.hovered == index
                            val active = hovered || item.selected
                            val distance = options.size - index
                            val target = Modifier.menuTarget(drag, index, choose)
                            GlassSurface(haze, CircleShape, Modifier.graphicsLayer {
                                val delay = .24f * distance / options.size
                                val p = ((progress - delay) / (1 - delay)).coerceIn(0f, 1f)
                                alpha = p
                                translationY = size.height * distance * (1 - p) * .66f
                                scaleX = .85f + .15f * p
                                scaleY = .8f + .2f * p
                            }, accent = active) {
                                Row(target.then(item.tag?.let { Modifier.testTag(it) } ?: Modifier)
                                    .semantics { selected = item.selected || hovered }
                                    .clickable(enabled = expanded, role = Role.Button, onClick = choose)
                                    .heightIn(min = 50.dp).padding(horizontal = 18.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    val ink = if (active) colors.onPrimary else colors.onSurface
                                    item.icon?.let { Icon(painterResource(it), null, Modifier.size(22.dp), ink) }
                                    Text(item.label, Modifier.weight(1f, fill = false), color = ink, style = MaterialTheme.typography.titleSmall)
                                    if (item.unread) UnreadDot()
                                    item.count?.let { Text(it.toString(), color = ink, style = MaterialTheme.typography.labelLarge) }
                                }
                            }
                        }
                    }
                }
                GlassActionButton(onDismiss, Modifier.width(width).height(height).graphicsLayer {
                    alpha = progress.coerceIn(0f, 1f)
                }, padding = PaddingValues(0.dp)) {
                    Icon(painterResource(R.drawable.ic_close), stringResource(R.string.action_back),
                        Modifier.graphicsLayer { rotationZ = (progress - 1f) * 90f })
                }
            }
        }
    }
}
