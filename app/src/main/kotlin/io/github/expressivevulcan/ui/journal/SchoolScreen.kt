package io.github.expressivevulcan.ui.journal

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
import android.text.style.URLSpan
import android.widget.Toast
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.core.text.HtmlCompat
import io.github.expressivevulcan.ui.home.reviewKey
import java.net.URI
import java.time.LocalDate

@Composable
internal fun SchoolScreen(onOpen: (SchoolPage) -> Unit, onBack: () -> Unit) {
    SubPageScaffold(stringResource(R.string.journal_school), onBack) {
        LazyColumn(contentPadding = pageContentPadding(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            val pages = SchoolPage.entries.filter { it != SchoolPage.Homework }
            itemsIndexed(pages) { index, page ->
                GroupRow(rowPosition(index, pages.size), { onOpen(page) }, stringResource(page.title),
                    leading = { RowIcon(page.icon) })
            }
        }
    }
}

@Composable
internal fun SearchField(value: String, onChange: (String) -> Unit, label: Int = R.string.journal_search) {
    OutlinedTextField(value, onChange, Modifier.fillMaxWidth(), singleLine = true,
        placeholder = { Text(stringResource(label)) }, shape = RoundedCornerShape(24.dp),
        leadingIcon = { Icon(painterResource(R.drawable.ic_search), null) })
}

@Composable
internal fun Filters(labels: List<Int>, selected: Int, onSelect: (Int) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(labels) { index, label ->
            FilterChip(selected == index, { onSelect(index) }, { Text(stringResource(label)) },
                shape = MaterialTheme.shapes.extraLarge)
        }
    }
}

@Composable
internal fun Hint(text: String, error: Boolean = false) {
    Text(text, Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodyMedium,
        color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun JournalController.RefreshRow(shelf: Shelf, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (loading[shelf] == true) {
            CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.dp)
        } else {
            if (failed[shelf] == true) Box(Modifier.weight(1f)) { Hint(stringResource(R.string.journal_error), true) }
            IconButton({ refresh(shelf) }) {
                Icon(painterResource(R.drawable.ic_refresh), stringResource(R.string.action_refresh))
            }
        }
    }
}

internal fun safeLink(link: String): Boolean = runCatching {
    val uri = URI(link)
    uri.scheme.equals("https", true) && uri.host != null && uri.userInfo == null
}.getOrDefault(false)

@Composable
private fun WebLink(title: String, link: String) {
    val handler = LocalUriHandler.current
    val context = LocalContext.current
    TextButton(onClick = {
        try {
            handler.openUri(link)
        } catch (_: IllegalArgumentException) {
            Toast.makeText(context, R.string.journal_link_error, Toast.LENGTH_SHORT).show()
        }
    }) { Text(title) }
}

@Composable
internal fun EntryBody(row: JournalEntry) {
    val (text, links) = remember(row.body) {
        val html = if (Regex("<[a-zA-Z/][^>]*>").containsMatchIn(row.body)) {
            HtmlCompat.fromHtml(row.body, HtmlCompat.FROM_HTML_MODE_COMPACT)
        } else null
        val plain = html?.toString()?.trim() ?: row.body
        val anchors = html?.getSpans(0, html.length, URLSpan::class.java)?.map { it.url }.orEmpty()
        val inline = Regex("""https://[^\s<>"]+""").findAll(plain).map { it.value.trimEnd('.', ',', ')') }
        plain to (anchors + inline).filter(::safeLink).distinct()
    }
    if (text.isNotBlank()) SelectionContainer { Text(text, style = MaterialTheme.typography.bodyLarge) }
    row.attachments.filter { safeLink(it.link) }.forEach { WebLink(it.name, it.link) }
    links.forEach { WebLink(URI(it).host, it) }
}

@Composable
internal fun BulletinScreen(
    page: SchoolPage,
    controller: JournalController,
    praise: List<BehaviourGradeEntity>,
    unread: Set<String>,
    onRead: (String) -> Unit,
    onBack: () -> Unit,
) {
    val shelf = page.shelf
    val homework = shelf == Shelf.Homework
    val flags by controller.flags.collectAsStateWithLifecycle()
    val account by controller.store.account.collectAsStateWithLifecycle(null)
    val today = LocalDate.now()
    var filter by rememberSaveable(page) { mutableIntStateOf(0) }
    var query by rememberSaveable(page) { mutableStateOf("") }
    val rows = if (shelf == null) emptyList() else {
        LaunchedEffect(shelf) { controller.refresh(shelf) }
        remember(shelf) { controller.store.entries(shelf) }.collectAsStateWithLifecycle(emptyList()).value
    }
    val shown = remember(rows, query, filter, flags, today) {
        rows.filter { row ->
            val past = row.date?.isBefore(today) == true
            val finished = "done:${row.id}" in flags
            val matches = listOf(row.title, row.detail, row.body).any { it.contains(query.trim(), true) }
            matches && when {
                homework -> filter == 0 || (filter == 2) == finished
                shelf == Shelf.Announcements -> true
                else -> filter == 2 || (filter == 1) == past
            }
        }.let { matching ->
            when {
                homework -> matching.sortedWith(compareBy(
                    { "done:${it.id}" in flags },
                    { it.date?.isBefore(today) == true },
                    { it.date?.let { due -> kotlin.math.abs(due.toEpochDay() - today.toEpochDay()) } },
                ))
                shelf == Shelf.Announcements || filter == 1 -> matching
                else -> matching.sortedWith(compareBy({ it.date }, { it.time }))
            }
        }
    }
    SubPageScaffold(stringResource(page.title), onBack) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = pageContentPadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (page) {
                SchoolPage.Surveys -> item {
                    val link = account?.questionnaireRoot?.takeIf(::safeLink)
                    if (link == null) Hint(stringResource(R.string.journal_no_survey)) else {
                        Hint(stringResource(R.string.journal_survey_hint))
                        WebLink(URI(link).host, link)
                    }
                }
                SchoolPage.Praise -> {
                    val positive = praise.filter { it.positive ?: ((it.content.removeSuffix("p").toIntOrNull() ?: 0) > 0) }
                    item { Hint(stringResource(R.string.journal_praise_hint)) }
                    if (positive.isEmpty()) item { Hint(stringResource(R.string.journal_nothing)) }
                    itemsIndexed(positive, key = { _, row -> row.id }) { index, row ->
                        val key = row.reviewKey()
                        GroupRow(rowPosition(index, positive.size), if (key in unread) ({ onRead(key) }) else null,
                            listOfNotNull(row.columnName, row.content).joinToString(" ").ifBlank { stringResource(page.title) },
                            subtitle = listOfNotNull(row.comment, row.teacherName, row.createdAt?.let { shortDate(it) }).joinToString("\n"),
                            leading = { RowIcon(R.drawable.ic_star_fill) }, indicator = RowIndicator.None, unread = key in unread)
                    }
                }
                else -> {
                    val source = requireNotNull(shelf)
                    item {
                        SearchField(query, { query = it })
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) {
                                if (source != Shelf.Announcements) Filters(
                                    if (homework) listOf(R.string.journal_all, R.string.journal_todo, R.string.journal_done)
                                    else listOf(R.string.journal_upcoming, R.string.journal_past, R.string.journal_all),
                                    filter, { filter = it })
                            }
                            if (controller.failed[source] != true) with(controller) { RefreshRow(source) }
                        }
                        if (controller.failed[source] == true) with(controller) { RefreshRow(source) }
                        if (homework) Hint(stringResource(R.string.journal_homework_hint))
                        if (shown.isEmpty() && controller.loading[source] != true && controller.failed[source] != true) {
                            Hint(stringResource(if (rows.isEmpty()) R.string.journal_nothing else R.string.journal_no_match))
                        }
                    }
                    itemsIndexed(shown, key = { _, row -> row.id }) { index, row ->
                        val done = "done:${row.id}" in flags
                        if (row.date != null && row.date != shown.getOrNull(index - 1)?.date) SectionLabel(shortDate(row.date!!))
                        BulletinCard(row, page, done, today) { controller.flag("done:${row.id}", !done) }
                    }
                }
            }
        }
    }
}

@Composable
private fun BulletinCard(row: JournalEntry, page: SchoolPage, done: Boolean, today: LocalDate, toggle: () -> Unit) {
    val homework = page == SchoolPage.Homework
    val colors = MaterialTheme.colorScheme
    Surface(color = if (done) colors.secondaryContainer else colors.surfaceContainerHigh, shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(row.title.ifBlank { stringResource(page.title) }, style = MaterialTheme.typography.titleMedium)
                    val details = listOf(row.time, row.detail).filter(String::isNotBlank).joinToString(" · ")
                    if (details.isNotBlank()) Text(details, style = MaterialTheme.typography.bodySmall)
                }
                if (homework) IconToggleButton(done, { toggle() }) {
                    Icon(painterResource(if (done) R.drawable.ic_check_circle_fill else R.drawable.ic_radio_button_unchecked),
                        stringResource(R.string.journal_done))
                }
            }
            if (homework && !done && row.date?.isBefore(today) == true) Hint(stringResource(R.string.journal_overdue), true)
            if (row.answerRequired) Hint(stringResource(R.string.journal_answer))
            EntryBody(row)
        }
    }
}

@Composable
internal fun JustifyDialog(controller: JournalController) {
    val row = controller.request ?: return
    var reason by remember(row) { mutableStateOf("") }
    val busy = controller.submitting
    AlertDialog(
        onDismissRequest = { if (!busy) controller.request = null },
        title = { Text(stringResource(R.string.journal_justify)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(listOfNotNull(row.subjectName, shortDate(row.date), row.startTime?.toString()).joinToString(" · "))
                OutlinedTextField(reason, { reason = it }, label = { Text(stringResource(R.string.journal_reason)) },
                    minLines = 3, enabled = !busy)
                if (controller.requestFailed) Hint(stringResource(R.string.journal_justify_error), true)
                if (busy) LinearProgressIndicator()
            }
        },
        confirmButton = {
            Button({ controller.justify(reason) }, enabled = !busy && reason.isNotBlank()) { Text(stringResource(R.string.journal_send)) }
        },
        dismissButton = {
            TextButton({ controller.request = null }, enabled = !busy) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
