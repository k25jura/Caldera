package io.github.expressivevulcan.ui.journal

import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.Shelf
import io.github.expressivevulcan.ui.components.*
import io.github.expressivevulcan.ui.components.pageSides
import io.github.expressivevulcan.ui.theme.AppSpring

@Composable
internal fun MailBar(
    folder: Mailbox,
    expanded: Boolean,
    onExpanded: (Boolean) -> Unit,
    onChoose: (Mailbox) -> Unit,
    query: String,
    onQuery: (String) -> Unit,
    searching: Boolean,
    onSearch: () -> Unit,
    onClose: () -> Unit,
    onCompose: () -> Unit,
    counts: Map<Shelf, Int>,
) {
    val haze = LocalPageOverlay.current.hazeState
    val searchProgress by animateFloatAsState(if (searching) 1f else 0f, AppSpring.indicator())
    val menuProgress by animateFloatAsState(if (expanded) 1f else 0f, AppSpring.indicator())
    val density = LocalDensity.current
    var folderWidth by remember { mutableStateOf(116.dp) }
    val drag = remember { MenuDrag() }
    // Both side controls keep their natural size while the field travels over them.
    val progress = searchProgress.coerceAtMost(1f)
    val menu = menuProgress
    val shown = (1f - menu).coerceIn(0f, 1f)
    Box(
        Modifier.fillMaxWidth().padding(pageSides(bottom = 12.dp))
            .then(if (expanded) Modifier.clearAndSetSemantics {} else Modifier),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (progress < 1f) {
            GlassSurface(haze, CircleShape, Modifier
                .onSizeChanged { folderWidth = with(density) { it.width.toDp() } }
                .graphicsLayer {
                    alpha = (1 - 2 * progress).coerceIn(0f, 1f) * shown
                    translationX = -size.width * progress * .3f
                }) {
                val description = stringResource(R.string.journal_folders)
                Row(
                    Modifier.heightIn(min = 56.dp).menuTrigger(drag)
                        .combinedClickable(role = Role.Button,
                            onLongClick = { drag.start(); onExpanded(true) },
                            onClick = { onExpanded(true) })
                        .semantics { contentDescription = description }.testTag("mail_folders")
                        .padding(start = 16.dp, end = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(painterResource(folder.icon), null, Modifier.size(20.dp))
                    Text(stringResource(folder.label), Modifier.widthIn(max = 94.dp),
                        style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(painterResource(R.drawable.ic_expand_more), null, Modifier.size(18.dp).rotate(180f))
                }
            }
            GlassActionButton(onCompose, Modifier.align(Alignment.CenterEnd).size(56.dp)
                .graphicsLayer {
                    alpha = (1 - 2 * progress).coerceIn(0f, 1f) * shown
                    translationX = size.width * progress * .32f
                    translationY = size.height * menu * .45f
                }, padding = PaddingValues(0.dp)) {
                Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.journal_mail_new))
            }
        }
        GlassSearchField(
            query, onQuery, stringResource(R.string.journal_search),
            Modifier.padding(start = (folderWidth + 8.dp) * (1f - progress), end = 66.dp * (1f - progress))
                .graphicsLayer { alpha = shown; translationY = size.height * menu * .5f },
            fieldModifier = Modifier.testTag("mail_search").onFocusChanged { if (it.hasFocus) onSearch() },
            onClose = if (searching) onClose else null,
        )
    }
    PillMenu(expanded, { onExpanded(false) }, Mailbox.entries.map { item ->
        GlassMenuItem(stringResource(item.label), item.icon, selected = folder == item,
            tag = "folder_${item.name}", count = counts[item.shelf]) { onChoose(item) }
    }, fromStart = true, width = folderWidth, height = 56.dp, drag = drag)
}

@Composable
internal fun MailFilters(
    inbox: Boolean,
    unread: Boolean,
    starred: Boolean,
    unreadCount: Int,
    starredCount: Int,
    toggleUnread: () -> Unit,
    toggleStarred: () -> Unit,
) {
    FilterPills(Modifier.padding(bottom = 6.dp)) { compact ->
        if (inbox) FilterPill(unread, R.drawable.ic_mark_email_unread, R.string.journal_unread, compact, toggleUnread, unreadCount)
        FilterPill(starred, if (starred) R.drawable.ic_star_fill else R.drawable.ic_star,
            R.string.journal_starred, compact, toggleStarred, starredCount)
    }
}

@Composable
internal fun FilterPills(modifier: Modifier = Modifier, content: @Composable (compact: Boolean) -> Unit) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val compact = maxWidth / LocalDensity.current.fontScale < 330.dp
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp, Alignment.CenterHorizontally),
        ) { content(compact) }
    }
}

@Composable
internal fun FilterPill(selected: Boolean, icon: Int, label: Int, compact: Boolean, onClick: () -> Unit, count: Int? = null) {
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val fill by animateColorAsState(if (selected) colors.primary else colors.surfaceContainerHigh, motion.fastEffectsSpec())
    val ink by animateColorAsState(if (selected) colors.onPrimary else colors.onSurfaceVariant, motion.fastEffectsSpec())
    Surface(
        selected, onClick, color = fill, contentColor = ink, shape = CircleShape,
        modifier = Modifier.padding(vertical = 5.dp).heightIn(min = 38.dp),
    ) {
        Row(Modifier.padding(horizontal = if (compact) 10.dp else 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 7.dp)) {
            Icon(painterResource(icon), null, Modifier.size(if (compact) 16.dp else 18.dp))
            Text(stringResource(label), style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge)
            if (count != null) Text(count.toString(), style = MaterialTheme.typography.labelMedium)
        }
    }
}
