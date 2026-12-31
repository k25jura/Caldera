package io.github.expressivevulcan.ui.journal

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.JournalEntry
import io.github.expressivevulcan.data.db.Shelf
import io.github.expressivevulcan.ui.components.GlassSurface
import io.github.expressivevulcan.ui.components.LocalPageOverlay
import io.github.expressivevulcan.ui.components.Prompt
import io.github.expressivevulcan.ui.components.pageHeaderFade
import io.github.expressivevulcan.ui.theme.AppSpring

private val ActionsOrigin = TransformOrigin(1f, .5f)

@Composable
internal fun MailAction(icon: Int, label: Int, enabled: Boolean = true, onClick: () -> Unit) {
    IconButton(onClick, enabled = enabled) {
        Icon(painterResource(icon), stringResource(label), Modifier.size(22.dp))
    }
}

@Composable
internal fun SelectionBar(
    selected: List<JournalEntry>,
    flags: Set<String>,
    all: Boolean,
    busy: Boolean,
    onCancel: () -> Unit,
    refresh: (() -> Unit)?,
    onSelectAll: () -> Unit,
    onStar: (Boolean) -> Unit,
    onMark: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    val haze = LocalPageOverlay.current.hazeState
    val count = stringResource(R.string.journal_selected, selected.size)
    val motion = MaterialTheme.motionScheme
    val selecting = selected.isNotEmpty()
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        AnimatedVisibility(!selecting,
            enter = fadeIn(motion.defaultEffectsSpec()) + scaleIn(AppSpring.pop(), .8f),
            exit = fadeOut(motion.fastEffectsSpec()) + scaleOut(AppSpring.popAway(), .8f)) {
            Text(stringResource(R.string.journal_mail), Modifier.pageHeaderFade().testTag("page_title"),
                style = MaterialTheme.typography.titleLarge)
        }
        GlassSurface(haze, CircleShape, Modifier.align(Alignment.CenterStart)) {
            Row(Modifier.animateContentSize(AppSpring.pop(), Alignment.CenterStart),
                verticalAlignment = Alignment.CenterVertically) {
                val turn by animateFloatAsState(if (selecting) 1f else 0f, AppSpring.pop())
                IconButton(onClick = onCancel) {
                    AnimatedContent(selecting,
                        transitionSpec = { fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.defaultEffectsSpec()) },
                        modifier = Modifier.graphicsLayer { rotationZ = turn * 90f },
                    ) { cancel ->
                        Icon(painterResource(if (cancel) R.drawable.ic_close else R.drawable.ic_arrow_back),
                            stringResource(if (cancel) R.string.action_cancel else R.string.action_back), Modifier.size(24.dp))
                    }
                }
                if (selecting) Text(selected.size.toString(),
                    Modifier.padding(end = 14.dp).clearAndSetSemantics { contentDescription = count },
                    style = MaterialTheme.typography.titleMedium, maxLines = 1)
            }
        }
        GlassSurface(haze, CircleShape, Modifier.align(Alignment.CenterEnd)) {
            AnimatedContent(
                selected, contentKey = { it.isNotEmpty() }, contentAlignment = Alignment.CenterEnd,
                transitionSpec = {
                    ((fadeIn(motion.defaultEffectsSpec()) + scaleIn(AppSpring.pop(), .6f, ActionsOrigin))
                        togetherWith (fadeOut(motion.fastEffectsSpec()) + scaleOut(AppSpring.popAway(), .6f, ActionsOrigin)))
                        .using(SizeTransform { _, _ -> AppSpring.pop() })
                },
            ) { messages ->
                if (messages.isEmpty()) {
                    if (refresh != null) MailAction(R.drawable.ic_refresh, R.string.action_refresh, onClick = refresh)
                    else Spacer(Modifier.height(48.dp))
                    return@AnimatedContent
                }
                val shelf = messages.first().shelf
                val drafts = shelf == Shelf.Drafts
                Row {
                    MailAction(if (all) R.drawable.ic_deselect else R.drawable.ic_select_all,
                        if (all) R.string.journal_deselect_all else R.string.journal_select_all,
                        onClick = if (all) onCancel else onSelectAll)
                    if (!drafts) {
                        val starred = messages.all { it.starred(flags) }
                        MailAction(if (starred) R.drawable.ic_star_fill else R.drawable.ic_star,
                            if (starred) R.string.journal_unstar else R.string.journal_star) { onStar(!starred) }
                    }
                    if (shelf == Shelf.Inbox && messages.any { !it.withdrawn }) {
                        val unread = messages.any { it.isUnread(flags) }
                        MailAction(if (unread) R.drawable.ic_mark_email_read else R.drawable.ic_mark_email_unread,
                            if (unread) R.string.journal_mark_read else R.string.journal_mark_unread) { onMark(unread) }
                    }
                    if (shelf != Shelf.Trash) {
                        MailAction(R.drawable.ic_delete, if (drafts) R.string.journal_discard_many else R.string.journal_move_trash,
                            !busy && messages.none { it.id.startsWith("local-sent:") }, onDelete)
                    }
                }
            }
        }
    }
}

@Composable
internal fun RemoveDialog(messages: List<JournalEntry>, onCancel: () -> Unit, onConfirm: () -> Unit) {
    val drafts = messages.first().shelf == Shelf.Drafts
    Prompt(
        title = stringResource(when {
            !drafts -> R.string.journal_trash_confirm
            messages.size == 1 -> R.string.journal_discard_confirm
            else -> R.string.journal_discard_selected
        }),
        action = stringResource(if (drafts) R.string.journal_discard_many else R.string.journal_delete),
        destructive = true,
        onCancel = onCancel,
        onConfirm = onConfirm,
    )
}
