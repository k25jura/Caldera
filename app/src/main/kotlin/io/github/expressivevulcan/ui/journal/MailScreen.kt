package io.github.expressivevulcan.ui.journal

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.JournalEntry
import io.github.expressivevulcan.data.db.Shelf
import io.github.expressivevulcan.ui.components.*

internal enum class Mailbox(val shelf: Shelf, val label: Int, val icon: Int, val empty: Int) {
    Inbox(Shelf.Inbox, R.string.journal_inbox, R.drawable.ic_inbox, R.string.journal_empty_inbox),
    Sent(Shelf.Sent, R.string.journal_sent, R.drawable.ic_send, R.string.journal_empty_sent),
    Drafts(Shelf.Drafts, R.string.journal_drafts, R.drawable.ic_drafts, R.string.journal_empty_drafts),
    Trash(Shelf.Trash, R.string.journal_trash, R.drawable.ic_delete, R.string.journal_empty_trash),
}

@Composable
internal fun MailScreen(
    controller: JournalController,
    onCompose: (JournalEntry?) -> Unit,
    onRead: (JournalEntry) -> Unit,
    onBack: () -> Unit,
) {
    var folder by rememberSaveable { mutableStateOf(Mailbox.Inbox) }
    val shelf = folder.shelf
    val drafts = shelf == Shelf.Drafts
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    var unreadOnly by rememberSaveable { mutableStateOf(false) }
    var starredOnly by rememberSaveable { mutableStateOf(false) }
    var selection by rememberSaveable { mutableStateOf(listOf<String>()) }
    var confirm by remember { mutableStateOf<List<JournalEntry>?>(null) }
    val focus = LocalFocusManager.current
    val flags by controller.flags.collectAsStateWithLifecycle()
    val account by controller.store.account.collectAsStateWithLifecycle(null)
    val noBox = !drafts && account?.let { !it.isSample && it.boxKey.isNullOrBlank() } == true
    val canRefresh = account != null && !drafts && !noBox
    val entries by key(shelf) {
        remember { controller.store.entries(shelf) }.collectAsStateWithLifecycle(null)
    }
    val matching = matchingEntries(entries.orEmpty(), query)
    val rows = remember(matching, flags, unreadOnly, starredOnly) {
        matching.orEmpty().filter { row ->
            (!unreadOnly || row.isUnread(flags)) && (!starredOnly || row.starred(flags))
        }
    }
    val ids = remember(selection) { selection.toSet() }
    val selected = remember(rows, ids) { rows.filter { it.id in ids } }
    val selecting = selected.isNotEmpty()
    val loading = controller.loading[shelf] == true
    val failed = controller.failed[shelf] == true
    val list = rememberLazyListState()
    // Reset on an actual filter change, preserving position when returning from the reader.
    fun changeQuery(text: String) {
        if (query != text) list.requestScrollToItem(0)
        query = text
    }
    fun closeSearch() {
        focus.clearFocus()
        searching = false
        changeQuery("")
    }
    fun toggle(id: String) {
        focus.clearFocus()
        selection = if (id in selection) selection - id else selection + id
    }
    fun back() {
        when {
            expanded -> expanded = false
            selecting -> selection = emptyList()
            searching -> closeSearch()
            else -> onBack()
        }
    }
    BackHandler(selecting || searching || expanded) { back() }
    LaunchedEffect(shelf, canRefresh) { if (canRefresh) controller.refresh(shelf) }
    LaunchedEffect(rows, entries != null, matching != null) {
        if (entries != null && matching != null && selected.size != selection.size) selection = selected.map { it.id }
    }
    SubPageScaffold(
        stringResource(R.string.journal_mail), ::back,
        modifier = Modifier.imePadding(),
        onRefresh = if (canRefresh) ({ controller.refresh(shelf) }) else null,
        header = if (!selecting) null else ({
            SelectionBar(
                selected, flags, selected.size == rows.size, controller.removing, ::back,
                onSelectAll = { selection = rows.map { it.id } },
                onStar = {
                    controller.star(selected.map { it.id }, it)
                    selection = emptyList()
                },
                onMark = { read ->
                    controller.markRead(selected.filterNot { it.withdrawn }, read)
                    selection = emptyList()
                },
                onDelete = { confirm = selected },
            )
        }),
        bottomBar = {
            AnimatedVisibility(visible = !selecting) {
                MailBar(
                    folder, expanded, { expanded = it },
                    onChoose = {
                        list.requestScrollToItem(0)
                        folder = it
                        unreadOnly = false
                        starredOnly = false
                        closeSearch()
                    },
                    query, ::changeQuery, searching, { searching = true }, ::closeSearch,
                    onCompose = { onCompose(null) },
                )
            }
        },
    ) {
        RefreshablePage(loading, { controller.refresh(shelf) }, canRefresh && !selecting && !expanded) {
            LazyColumn(
                state = list,
                modifier = Modifier.fillMaxSize().testTag("mail_list"),
                contentPadding = pageContentPadding(),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                if (!drafts && !noBox) item(key = "filters") {
                    MailFilters(shelf == Shelf.Inbox, unreadOnly, starredOnly, {
                        list.requestScrollToItem(0)
                        unreadOnly = !unreadOnly
                        selection = emptyList()
                    }, {
                        list.requestScrollToItem(0)
                        starredOnly = !starredOnly
                        selection = emptyList()
                    })
                }
                if (controller.removing || matching == null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                if (failed && rows.isNotEmpty()) item { Hint(stringResource(R.string.journal_error), true) }
                if (rows.isEmpty() && entries != null && matching != null && !loading) item(key = "empty") {
                    val message = when {
                        noBox -> R.string.journal_no_box
                        failed -> R.string.journal_error
                        query.isNotBlank() || (unreadOnly && starredOnly) -> R.string.journal_no_match
                        unreadOnly -> R.string.journal_empty_unread
                        starredOnly -> R.string.journal_empty_starred
                        else -> folder.empty
                    }
                    val icon = when {
                        failed || noBox -> R.drawable.ic_info
                        query.isNotBlank() -> R.drawable.ic_search_off
                        starredOnly -> R.drawable.ic_star
                        unreadOnly -> R.drawable.ic_mark_email_read
                        else -> folder.icon
                    }
                    EmptyState(stringResource(message), icon, Modifier.fillParentMaxHeight(if (drafts) 1f else .86f))
                }
                itemsIndexed(rows, key = { _, row -> "${row.shelf}:${row.id}" }) { index, row ->
                    val picked = row.id in ids
                    MailRow(
                        row, rowPosition(index, rows.size), row.isUnread(flags), row.starred(flags),
                        picked, selecting, modifier = Modifier.animateItem(),
                        onToggle = { toggle(row.id) },
                        onOpen = {
                            focus.clearFocus()
                            if (drafts) onCompose(row) else onRead(row)
                        },
                        onStar = { controller.star(listOf(row.id), it) },
                    )
                }
            }
        }
    }
    confirm?.let { messages ->
        RemoveDialog(messages, onCancel = { confirm = null }) {
            controller.remove(shelf, messages.map { it.id })
            confirm = null
            selection = emptyList()
        }
    }
}

internal fun JournalEntry.starred(flags: Set<String>) = "star:$id" in flags
