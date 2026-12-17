package io.github.expressivevulcan.ui.journal

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.*
import io.github.expressivevulcan.ui.components.*
import io.github.expressivevulcan.ui.format.shortDate
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import io.github.expressivevulcan.ui.account.AccountAvatar
import io.github.expressivevulcan.ui.shell.initialsOf
import io.github.expressivevulcan.ui.teachers.nameKey

private val folders = listOf(Shelf.Inbox, Shelf.Sent, Shelf.Drafts, Shelf.Trash)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MailScreen(controller: JournalController, onCompose: (String) -> Unit, onBack: () -> Unit) {
    var folder by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var unreadOnly by rememberSaveable { mutableStateOf(false) }
    var starredOnly by rememberSaveable { mutableStateOf(false) }
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    val shelf = folders[folder]
    val flags by controller.flags.collectAsStateWithLifecycle()
    val account by controller.store.account.collectAsStateWithLifecycle(null)
    val noBox = account?.let { !it.isSample && it.boxKey.isNullOrBlank() } == true
    val entries by remember(shelf) { controller.store.entries(shelf) }.collectAsStateWithLifecycle(emptyList())
    val rows = remember(entries, shelf, flags, query, unreadOnly, starredOnly, opened) {
        entries.filter { row ->
            row.shelf == shelf && (row.id == opened || (
                (!unreadOnly || row.isUnread(flags)) && (!starredOnly || "star:${row.id}" in flags) &&
                    listOf(row.title, row.body, row.names()).any { it.contains(query.trim(), true) }))
        }
    }
    LaunchedEffect(shelf, noBox) { if (!noBox) controller.refresh(shelf) }
    BackHandler(opened != null) { opened = null }
    SubPageScaffold(stringResource(R.string.journal_mail), onBack, bottomBar = {
        Row(Modifier.fillMaxWidth().padding(horizontal = ScreenMargin, vertical = 10.dp), horizontalArrangement = Arrangement.End) {
            ExtendedFloatingActionButton(onClick = { onCompose(controller.begin()) },
                icon = { Icon(painterResource(R.drawable.ic_edit), null) }, text = { Text(stringResource(R.string.journal_mail_new)) })
        }
    }) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = pageContentPadding(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            item {
                Filters(listOf(R.string.journal_inbox, R.string.journal_sent, R.string.journal_drafts, R.string.journal_trash), folder) {
                    folder = it
                    opened = null
                    unreadOnly = false
                    starredOnly = false
                    query = ""
                }
                SearchField(query, { query = it; opened = null })
                if (shelf != Shelf.Drafts) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (shelf == Shelf.Inbox) item {
                                FilterChip(unreadOnly, { unreadOnly = !unreadOnly; opened = null },
                                    { Text(stringResource(R.string.journal_unread)) })
                            }
                            item {
                                FilterChip(starredOnly, { starredOnly = !starredOnly; opened = null },
                                    { Text(stringResource(R.string.journal_starred)) })
                            }
                        }
                        if (!noBox && controller.failed[shelf] != true) with(controller) { RefreshRow(shelf) }
                    }
                    if (noBox) Hint(stringResource(R.string.journal_no_box), true)
                    else if (controller.failed[shelf] == true) with(controller) { RefreshRow(shelf) }
                }
                if (rows.isEmpty() && controller.loading[shelf] != true && !noBox && controller.failed[shelf] != true) {
                    Hint(stringResource(if (query.isBlank() && !starredOnly && !unreadOnly) R.string.journal_nothing else R.string.journal_no_match))
                }
            }
            itemsIndexed(rows, key = { _, row -> "${row.shelf}:${row.id}" }) { index, row ->
                val open = opened == row.id
                val unread = row.isUnread(flags)
                val star = "star:${row.id}"
                val starred = star in flags
                val draft = shelf == Shelf.Drafts
                val label = row.names()
                GroupRow(rowPosition(index, rows.size), {
                    if (draft) onCompose(controller.begin(row)) else {
                        opened = row.id.takeUnless { open }
                        if (unread) controller.read(row)
                    }
                }, if (row.withdrawn) stringResource(R.string.journal_withdrawn) else row.title.ifBlank { stringResource(R.string.journal_no_subject) },
                    leading = if (label.isBlank()) null else ({
                        AccountAvatar(initialsOf(label), null, 38.dp)
                    }),
                    subtitle = listOfNotNull(label.takeIf { it.isNotBlank() }, row.date?.let { shortDate(it) }, row.time.take(5))
                        .filter { it.isNotBlank() }.joinToString(" · "),
                    trailing = if (draft) null else ({
                        IconToggleButton(starred, { controller.flag(star, it) }) {
                            Icon(painterResource(if (starred) R.drawable.ic_star_fill else R.drawable.ic_star),
                                stringResource(if (starred) R.string.journal_unstar else R.string.journal_star))
                        }
                        if (!unread) Spacer(Modifier.size(6.dp))
                    }),
                    indicator = if (draft) RowIndicator.Auto else RowIndicator.Expand(open),
                    containerColor = if (unread) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    unread = unread)
                AnimatedVisibility(open && !row.withdrawn) {
                    Surface(Modifier.fillMaxWidth().padding(vertical = 4.dp), shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainer) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            EntryBody(row)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (shelf == Shelf.Inbox) FilledTonalButton({ onCompose(controller.begin(row)) }) {
                                    Text(stringResource(R.string.journal_reply))
                                }
                                TextButton({ onCompose(controller.begin(row, forward = true)) }) {
                                    Text(stringResource(R.string.journal_forward))
                                }
                                if (shelf == Shelf.Inbox && !unread) {
                                    TextButton({
                                        controller.flag("unread:${row.id}", true)
                                        opened = null
                                    }) { Text(stringResource(R.string.journal_mark_unread)) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ComposeMail(controller: JournalController, id: String, teacher: String?, onBack: () -> Unit) {
    val account by controller.store.account.collectAsStateWithLifecycle(null)
    val contacts by remember { controller.store.entries(Shelf.Contacts) }.collectAsStateWithLifecycle(emptyList())
    val directory = remember(contacts) { contacts.flatMap { it.people } }
    val drafts by remember { controller.store.entries(Shelf.Drafts) }.collectAsStateWithLifecycle(emptyList())
    val saved = drafts.firstOrNull { it.id == id }
    val current = controller.draft?.takeIf { it.id == id } ?: saved ?: JournalEntry(Shelf.Drafts, id, "")
    var recipient by rememberSaveable { mutableStateOf(teacher.orEmpty()) }
    var matched by rememberSaveable { mutableStateOf(false) }
    var confirm by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val busy = controller.sending
    val sample = account?.isSample == true
    val noBox = !sample && account?.boxKey.isNullOrBlank()
    LaunchedEffect(controller.completed) { if (controller.completed == id) onBack() }
    LaunchedEffect(noBox) { if (!noBox) controller.refresh(Shelf.Contacts) }
    LaunchedEffect(saved) {
        if (saved != null && controller.draft == null && controller.completed != id) controller.edit(saved)
    }
    LaunchedEffect(directory, teacher) {
        if (!matched && teacher != null && recipient == teacher && current.people.isEmpty() && !busy) {
            directory.teacher(teacher)?.let {
                controller.edit(current.copy(people = listOf(it)))
                recipient = ""
                matched = true
            }
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { controller.flush(id) }
    DisposableEffect(id) { onDispose { controller.flush(id) } }
    BackHandler(busy) { }
    SubPageScaffold(stringResource(R.string.journal_mail_new), { if (!busy) onBack() }, Modifier.imePadding()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(pageContentPadding()),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Hint(stringResource(if (sample) R.string.journal_preview_send else R.string.journal_draft_hint))
            current.people.forEach { person ->
                InputChip(true, {
                    matched = true
                    controller.edit(current.copy(people = current.people - person))
                }, label = { Text("${person.name}  ×") }, enabled = !busy)
            }
            if (noBox) Hint(stringResource(R.string.journal_no_box), true)
            else {
                SearchField(recipient, { recipient = it; matched = true }, R.string.journal_recipient)
                if (controller.loading[Shelf.Contacts] == true || controller.failed[Shelf.Contacts] == true) {
                    with(controller) { RefreshRow(Shelf.Contacts) }
                }
                val options = remember(directory, recipient, current.people) {
                    directory.filter { address ->
                        current.people.none { it.key == address.key } && (recipient.isBlank() ||
                            nameKey(recipient).split(' ').all { it in nameKey(address.name) })
                    }.take(6)
                }
                if (recipient.isNotBlank() && options.isEmpty()) Hint(stringResource(R.string.journal_no_address))
                if (recipient.isNotBlank() || current.people.isEmpty()) {
                    options.forEachIndexed { index, address ->
                        GroupRow(rowPosition(index, options.size), if (busy) null else ({
                            controller.edit(current.copy(people = current.people + address))
                            recipient = ""
                            matched = true
                        }), address.name, subtitle = address.group, indicator = RowIndicator.None)
                    }
                }
            }
            OutlinedTextField(current.title, { controller.edit(current.copy(title = it)) }, Modifier.fillMaxWidth(),
                enabled = !busy, singleLine = true, label = { Text(stringResource(R.string.journal_subject)) }, shape = MaterialTheme.shapes.large)
            OutlinedTextField(current.body, { controller.edit(current.copy(body = it)) }, Modifier.fillMaxWidth(),
                enabled = !busy, minLines = 6, label = { Text(stringResource(R.string.journal_body)) }, shape = MaterialTheme.shapes.large)
            if (controller.draftError != 0) Hint(stringResource(controller.draftError), true)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton({ confirm = true }, enabled = !busy) { Text(stringResource(R.string.journal_discard)) }
                Button({ confirm = false }, enabled = !busy && !noBox && current.people.isNotEmpty() &&
                    current.title.isNotBlank() && current.body.isNotBlank() && recipient.isBlank()) {
                    Text(stringResource(R.string.journal_send))
                }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
    confirm?.let { discard ->
        val action = stringResource(if (discard) R.string.journal_discard else R.string.journal_send)
        AlertDialog(onDismissRequest = { confirm = null }, title = {
            Text(if (discard) stringResource(R.string.journal_discard_confirm)
                else stringResource(R.string.journal_send_confirm, current.names()))
        }, text = { Text(current.title) }, confirmButton = {
            TextButton({ confirm = null; controller.finish(discard, sample) }) { Text(action) }
        }, dismissButton = { TextButton({ confirm = null }) { Text(stringResource(R.string.action_cancel)) } })
    }
}
