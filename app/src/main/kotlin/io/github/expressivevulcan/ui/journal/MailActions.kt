package io.github.expressivevulcan.ui.journal

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.JournalEntry
import io.github.expressivevulcan.data.db.Shelf
import io.github.expressivevulcan.ui.components.GlassSurface
import io.github.expressivevulcan.ui.components.LocalPageOverlay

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
    onSelectAll: () -> Unit,
    onStar: (Boolean) -> Unit,
    onMark: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    val haze = LocalPageOverlay.current.hazeState
    val shelf = selected.first().shelf
    val drafts = shelf == Shelf.Drafts
    val count = stringResource(R.string.journal_selected, selected.size)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        GlassSurface(haze, CircleShape) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MailAction(R.drawable.ic_close, R.string.action_cancel, onClick = onCancel)
                Text(selected.size.toString(),
                    Modifier.padding(end = 14.dp).clearAndSetSemantics { contentDescription = count },
                    style = MaterialTheme.typography.titleMedium, maxLines = 1)
            }
        }
        Spacer(Modifier.weight(1f))
        GlassSurface(haze, CircleShape) {
            Row(Modifier.animateContentSize(MaterialTheme.motionScheme.fastSpatialSpec())) {
                MailAction(if (all) R.drawable.ic_deselect else R.drawable.ic_select_all,
                    if (all) R.string.journal_deselect_all else R.string.journal_select_all,
                    onClick = if (all) onCancel else onSelectAll)
                if (!drafts) {
                    val starred = selected.all { it.starred(flags) }
                    MailAction(if (starred) R.drawable.ic_star_fill else R.drawable.ic_star,
                        if (starred) R.string.journal_unstar else R.string.journal_star) { onStar(!starred) }
                }
                if (shelf == Shelf.Inbox && selected.any { !it.withdrawn }) {
                    val unread = selected.any { it.isUnread(flags) }
                    MailAction(if (unread) R.drawable.ic_mark_email_read else R.drawable.ic_mark_email_unread,
                        if (unread) R.string.journal_mark_read else R.string.journal_mark_unread) { onMark(unread) }
                }
                if (shelf != Shelf.Trash) {
                    MailAction(R.drawable.ic_delete, if (drafts) R.string.journal_discard_many else R.string.journal_move_trash,
                        !busy && selected.none { it.id.startsWith("local-sent:") }, onDelete)
                }
            }
        }
    }
}

@Composable
internal fun RemoveDialog(messages: List<JournalEntry>, onCancel: () -> Unit, onConfirm: () -> Unit) {
    val drafts = messages.first().shelf == Shelf.Drafts
    AlertDialog(
        onDismissRequest = onCancel,
        icon = { Icon(painterResource(R.drawable.ic_delete), null) },
        title = { Text(stringResource(if (drafts) R.string.journal_discard_selected else R.string.journal_trash_confirm)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.journal_selected, messages.size), style = MaterialTheme.typography.labelLarge)
                messages.take(5).forEach { Text(it.subject(), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                if (messages.size > 5) Text("…")
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(if (drafts) R.string.journal_discard_many else R.string.journal_move_trash))
            }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) } },
    )
}
