package io.github.expressivevulcan.ui.journal

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.JournalEntry
import io.github.expressivevulcan.data.db.Shelf
import io.github.expressivevulcan.data.person
import io.github.expressivevulcan.ui.account.AccountAvatar
import io.github.expressivevulcan.ui.components.*
import io.github.expressivevulcan.ui.components.PanePart
import io.github.expressivevulcan.ui.components.currentPane
import io.github.expressivevulcan.ui.components.pageSides
import io.github.expressivevulcan.ui.format.shortDate
import io.github.expressivevulcan.ui.shell.initialsOf
import kotlinx.coroutines.flow.map

@Composable
internal fun ReadMail(
    controller: JournalController,
    shelf: Shelf,
    id: String,
    onCompose: (JournalEntry, forward: Boolean) -> Unit,
    onBack: () -> Unit,
) {
    // Distinguish the first Room emission from a message removed during refresh.
    val snapshot by remember(shelf, id) { controller.store.entry(shelf, id).map { Result.success(it) } }
        .collectAsStateWithLifecycle(null)
    val row = snapshot?.getOrNull()
    val flags by controller.flags.collectAsStateWithLifecycle()
    var opened by rememberSaveable { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var moving by rememberSaveable { mutableStateOf(false) }
    val unread = row?.isUnread(flags) == true
    LaunchedEffect(unread) {
        if (!opened && unread) {
            opened = true
            controller.markRead(listOf(row), true)
        }
    }
    LaunchedEffect(snapshot, moving) {
        if (moving && snapshot != null && row == null) onBack()
    }
    SubPageScaffold(
        title = "",
        onBack = onBack,
        header = {
            val haze = LocalPageOverlay.current.hazeState
            if (currentPane().part != PanePart.Detail) GlassCircleButton(R.drawable.ic_arrow_back, stringResource(R.string.action_back), onBack, haze,
                Modifier.align(Alignment.CenterStart))
            if (row != null && shelf != Shelf.Trash) {
                GlassSurface(haze, CircleShape, Modifier.align(Alignment.CenterEnd)) {
                    Row {
                        if (shelf == Shelf.Inbox && !row.withdrawn) {
                            MailAction(R.drawable.ic_mark_email_unread, R.string.journal_mark_unread, !controller.removing) {
                                opened = true
                                controller.markRead(listOf(row), false)
                                onBack()
                            }
                        }
                        MailAction(R.drawable.ic_delete, R.string.journal_move_trash,
                            !controller.removing && !id.startsWith("local-sent:")) { confirm = true }
                    }
                }
            }
        },
        bottomBar = {
            if (row != null && !row.withdrawn) {
                Row(Modifier.fillMaxWidth().padding(pageSides(bottom = 12.dp)),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (shelf == Shelf.Inbox && row.people.isNotEmpty()) {
                        ResponseButton(R.drawable.ic_reply, R.string.journal_reply) { onCompose(row, false) }
                    }
                    ResponseButton(R.drawable.ic_forward, R.string.journal_forward) {
                        onCompose(row, true)
                    }
                }
            }
        },
    ) {
        if (row != null) {
            Letter(row, row.starred(flags), controller.removing, onStar = { controller.star(listOf(row.id), it) })
        } else if (snapshot != null && !moving) {
            EmptyState(stringResource(R.string.journal_unavailable), R.drawable.ic_mail, Modifier.fillMaxSize())
        }
    }
    if (confirm && row != null) {
        RemoveDialog(listOf(row), onCancel = { confirm = false }) {
            confirm = false
            moving = true
            controller.remove(shelf, listOf(id))
        }
    }
}

@Composable
private fun Letter(row: JournalEntry, starred: Boolean, busy: Boolean, onStar: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(pageContentPadding())
            .testTag("letter"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val label = row.correspondent()
            AccountAvatar(initialsOf(row.people.firstOrNull()?.person()?.name ?: label), null, 46.dp, Modifier.clearAndSetSemantics {})
            Column(Modifier.weight(1f)) {
                if (row.shelf == Shelf.Sent) {
                    Text(stringResource(R.string.journal_to), style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant)
                }
                Text(label, style = MaterialTheme.typography.titleMedium)
                row.people.singleOrNull()?.roleLabel()?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                row.date?.let { Text(shortDate(it), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant) }
                if (row.time.isNotEmpty()) Text(row.time.take(5), style = MaterialTheme.typography.labelLarge)
            }
        }
        Row(Modifier.padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(row.subject(), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            StarButton(starred, onStar)
        }
        if (!row.withdrawn) {
            Surface(shape = MaterialTheme.shapes.extraLarge, color = colors.surfaceContainerHigh) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    EntryBody(row)
                }
            }
        }
    }
}

@Composable
private fun RowScope.ResponseButton(icon: Int, label: Int, onClick: () -> Unit) {
    GlassActionButton(onClick, Modifier.weight(1f).heightIn(min = 54.dp),
        tonal = true, padding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)) {
        Icon(painterResource(icon), null, Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(label), textAlign = TextAlign.Center)
    }
}
