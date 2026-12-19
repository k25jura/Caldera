package io.github.expressivevulcan.ui.journal

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.style.TextDecoration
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
internal fun Hint(text: String, error: Boolean = false) {
    Text(text, Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodyMedium,
        color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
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
    val results = matchingEntries(rows, query)
    val shown = remember(results, filter, flags, today) {
        results.orEmpty().filter { row ->
            val past = row.date?.isBefore(today) == true
            val finished = "done:${row.id}" in flags
            when {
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
    val loading = shelf != null && controller.loading[shelf] == true
    val error = shelf != null && controller.failed[shelf] == true
    val list = rememberLazyListState()
    val search = page != SchoolPage.Surveys
    val positive = remember(page, praise, query) {
        if (page != SchoolPage.Praise) emptyList() else praise.filter { row ->
            val isPraise = row.positive ?: ((row.content.removeSuffix("p").toIntOrNull() ?: 0) > 0)
            isPraise && listOfNotNull(row.columnName, row.comment, row.teacherName, row.content)
                .any { it.contains(query.trim(), true) }
        }
    }
    SubPageScaffold(
        stringResource(page.title), onBack, modifier = Modifier.imePadding(),
        onRefresh = shelf?.let { { controller.refresh(it) } },
        bottomBar = if (!search) null else ({
            GlassSearchField(
                query, {
                    query = it
                    list.requestScrollToItem(0)
                }, stringResource(R.string.journal_search),
                Modifier.padding(start = ScreenMargin, end = ScreenMargin, bottom = 12.dp),
                fieldModifier = Modifier.testTag("journal_search"),
            )
        }),
    ) {
        RefreshablePage(loading, { shelf?.let(controller::refresh) }, enabled = shelf != null) {
            LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = pageContentPadding(),
                verticalArrangement = Arrangement.spacedBy(3.dp)) {
                when (page) {
                    SchoolPage.Surveys -> item {
                        val link = account?.questionnaireRoot?.takeIf(::safeLink)
                        if (link == null) {
                            EmptyState(stringResource(R.string.journal_no_survey), page.icon, Modifier.fillParentMaxHeight())
                        } else {
                            Column(Modifier.fillParentMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center) {
                                EmptyState(stringResource(R.string.journal_survey_hint), page.icon)
                                WebLink(URI(link).host, link)
                            }
                        }
                    }
                    SchoolPage.Praise -> {
                        item { JournalInfo(R.string.journal_praise_hint) }
                        if (positive.isEmpty()) item {
                            val label = if (query.isBlank()) R.string.journal_nothing else R.string.journal_no_match
                            EmptyState(stringResource(label), page.icon, Modifier.fillParentMaxHeight(.85f))
                        }
                        itemsIndexed(positive, key = { _, row -> row.id }) { index, row ->
                            val key = row.reviewKey()
                            GroupRow(rowPosition(index, positive.size), if (key in unread) ({ onRead(key) }) else null,
                                listOfNotNull(row.columnName, row.content).joinToString(" ").ifBlank { stringResource(page.title) },
                                subtitle = listOfNotNull(row.comment, row.teacherName, row.createdAt?.let { shortDate(it) })
                                    .joinToString("\n"),
                                leading = { RowIcon(page.icon) }, indicator = RowIndicator.None, unread = key in unread)
                        }
                    }
                    else -> {
                        if (shelf != Shelf.Announcements) item(key = "filters") {
                            BulletinFilters(homework, filter) {
                                filter = it
                                list.requestScrollToItem(0)
                            }
                        }
                        if (homework && rows.isNotEmpty()) item(key = "private") {
                            JournalInfo(R.string.journal_homework_hint)
                        }
                        if (error && shown.isNotEmpty()) item { Hint(stringResource(R.string.journal_error), true) }
                        if (results == null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                        if (shown.isEmpty() && results != null && !loading) item(key = "empty") {
                            val message = when {
                                error -> R.string.journal_error
                                query.isNotBlank() -> R.string.journal_no_match
                                homework && filter == 1 && rows.isNotEmpty() -> R.string.journal_no_pending
                                homework && rows.isEmpty() -> R.string.journal_no_homework
                                filter == 0 && page == SchoolPage.Meetings -> R.string.journal_no_meetings
                                filter == 0 && page in listOf(SchoolPage.Planned, SchoolPage.Extra) -> R.string.journal_no_lessons
                                rows.isEmpty() -> R.string.journal_nothing
                                else -> R.string.journal_no_match
                            }
                            EmptyState(stringResource(message),
                                if (query.isNotBlank()) R.drawable.ic_search_off else page.icon, Modifier.fillParentMaxHeight(.8f))
                        }
                        itemsIndexed(shown, key = { _, row -> row.id }) { index, row ->
                            val done = homework && "done:${row.id}" in flags
                            val date = row.date
                            Column(Modifier.animateItem()) {
                                if (date != null && date != shown.getOrNull(index - 1)?.date) SectionLabel(shortDate(date))
                                BulletinCard(row, page, done, today) { controller.flag("done:${row.id}", !done) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BulletinFilters(homework: Boolean, filter: Int, choose: (Int) -> Unit) {
    val items = if (homework) listOf(
        R.string.journal_all to R.drawable.ic_menu_book,
        R.string.journal_todo to R.drawable.ic_radio_button_unchecked,
        R.string.journal_done to R.drawable.ic_check_circle,
    ) else listOf(
        R.string.journal_upcoming to R.drawable.ic_schedule,
        R.string.journal_past to R.drawable.ic_event_busy,
        R.string.journal_all to R.drawable.ic_calendar_month,
    )
    FilterPills { compact ->
        items.forEachIndexed { index, (label, icon) ->
            FilterPill(index == filter, icon, label, compact) { choose(index) }
        }
    }
}

@Composable
private fun BulletinCard(row: JournalEntry, page: SchoolPage, done: Boolean, today: LocalDate, toggle: () -> Unit) {
    val homework = page == SchoolPage.Homework
    val colors = MaterialTheme.colorScheme
    val background by animateColorAsState(if (done) colors.surfaceContainer else colors.surfaceContainerHigh,
        MaterialTheme.motionScheme.fastEffectsSpec())
    val overdue = homework && !done && row.date?.isBefore(today) == true
    var expanded by rememberSaveable { mutableStateOf(false) }
    val hasContent = row.body.isNotBlank() || row.attachments.isNotEmpty()
    val preview = remember(row.body, homework) { if (homework) plainMessage(row.body).trim() else "" }
    val angle by animateFloatAsState(if (expanded) 180f else 0f, MaterialTheme.motionScheme.fastSpatialSpec())
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(background)
            .then(if (hasContent) Modifier.clickable { expanded = !expanded } else Modifier)
            .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (homework) {
                IconToggleButton(done, { toggle() }) {
                    Icon(painterResource(if (done) R.drawable.ic_check_circle_fill else R.drawable.ic_radio_button_unchecked),
                        stringResource(if (done) R.string.journal_todo else R.string.journal_done),
                        tint = if (overdue) colors.error else colors.primary)
                }
            } else RowIcon(page.icon)
            Column(Modifier.weight(1f)) {
                Text(row.title.ifBlank { stringResource(page.title) }, style = MaterialTheme.typography.titleMedium,
                    textDecoration = if (done) TextDecoration.LineThrough else null)
                val details = listOf(row.time, row.detail).filter(String::isNotBlank).joinToString(" · ")
                if (details.isNotBlank()) Text(details, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                if (overdue) Text(stringResource(R.string.journal_overdue), style = MaterialTheme.typography.labelMedium,
                    color = colors.error)
            }
            if (hasContent) Icon(
                painterResource(R.drawable.ic_expand_more),
                stringResource(if (expanded) R.string.row_expanded else R.string.row_collapsed),
                Modifier.rotate(angle), tint = colors.onSurfaceVariant,
            )
        }
        if (row.answerRequired) JournalInfo(R.string.journal_answer)
        if (expanded) {
            Column(Modifier.fillMaxWidth().padding(4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                EntryBody(row)
            }
        } else if (preview.isNotEmpty() && !done) {
            Text(preview, Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
