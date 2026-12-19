package io.github.expressivevulcan.ui.journal

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.ui.components.*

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
) {
    val colors = MaterialTheme.colorScheme
    val haze = LocalPageOverlay.current.hazeState
    val motion = MaterialTheme.motionScheme
    val show = fadeIn(motion.fastEffectsSpec()) + expandHorizontally(motion.defaultSpatialSpec())
    val hide = fadeOut(motion.fastEffectsSpec()) + shrinkHorizontally(motion.defaultSpatialSpec())
    val barAlpha by animateFloatAsState(if (expanded) 0f else 1f, motion.fastEffectsSpec())
    Row(
        Modifier.fillMaxWidth().padding(start = ScreenMargin, end = ScreenMargin, bottom = 12.dp)
            .graphicsLayer { alpha = barAlpha }
            .then(if (expanded) Modifier.clearAndSetSemantics {} else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedVisibility(!searching, enter = show, exit = hide) {
            GlassSurface(haze, CircleShape, Modifier.padding(end = 8.dp)) {
                val description = stringResource(R.string.journal_folders)
                Row(
                    Modifier.heightIn(min = 56.dp).clickable(role = Role.Button) { onExpanded(true) }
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
        }
        GlassSearchField(
            query, onQuery, stringResource(R.string.journal_search), Modifier.weight(1f),
            fieldModifier = Modifier.testTag("mail_search").onFocusChanged { if (it.hasFocus) onSearch() },
            onClose = if (searching) onClose else null,
        )
        AnimatedVisibility(!searching, enter = show, exit = hide) {
            FilledIconButton(onClick = onCompose, modifier = Modifier.padding(start = 10.dp).size(56.dp)) {
                Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.journal_mail_new))
            }
        }
    }
    PageOverlaySlot {
        // The menu owns all taps until dismissed, including taps over the other bottom controls.
        AnimatedVisibility(
            visible = expanded,
            modifier = Modifier.zIndex(2f),
            enter = fadeIn(motion.fastEffectsSpec()),
            exit = fadeOut(motion.fastEffectsSpec()),
        ) {
            Box(
                Modifier.fillMaxSize().background(colors.scrim.copy(alpha = .46f)).clickable(
                    interactionSource = remember { MutableInteractionSource() }, indication = null,
                ) { onExpanded(false) },
                contentAlignment = Alignment.BottomStart,
            ) {
                Column(
                    Modifier.systemBarsPadding().padding(start = ScreenMargin, bottom = 12.dp)
                        .verticalScroll(rememberScrollState(), reverseScrolling = true),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Mailbox.entries.forEach { item ->
                        val selected = item == folder
                        FilledTonalButton(
                            onClick = {
                                onExpanded(false)
                                onChoose(item)
                            },
                            modifier = Modifier.heightIn(min = 52.dp).testTag("folder_${item.name}")
                                .semantics { this.selected = selected }
                                .animateEnterExit(
                                    enter = slideInVertically(motion.defaultSpatialSpec()) {
                                        it * (Mailbox.entries.size - item.ordinal)
                                    },
                                    exit = slideOutVertically(motion.fastSpatialSpec()) { it },
                                ),
                            colors = if (selected) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(),
                            contentPadding = PaddingValues(horizontal = 20.dp),
                        ) {
                            Icon(painterResource(item.icon), null, Modifier.size(22.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(stringResource(item.label), style = MaterialTheme.typography.titleSmall)
                        }
                    }
                    FilledIconButton({ onExpanded(false) }, Modifier.size(56.dp)) {
                        Icon(painterResource(R.drawable.ic_close), stringResource(R.string.action_back))
                    }
                }
            }
        }
    }
}

@Composable
internal fun MailFilters(
    inbox: Boolean,
    unread: Boolean,
    starred: Boolean,
    toggleUnread: () -> Unit,
    toggleStarred: () -> Unit,
) {
    FilterPills(Modifier.padding(bottom = 6.dp)) { compact ->
        if (inbox) FilterPill(unread, R.drawable.ic_mark_email_unread, R.string.journal_unread, compact, toggleUnread)
        FilterPill(starred, if (starred) R.drawable.ic_star_fill else R.drawable.ic_star,
            R.string.journal_starred, compact, toggleStarred)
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
internal fun FilterPill(selected: Boolean, icon: Int, label: Int, compact: Boolean, onClick: () -> Unit) {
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
        }
    }
}
