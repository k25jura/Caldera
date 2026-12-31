package io.github.expressivevulcan.ui.journal

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.*
import io.github.expressivevulcan.ui.components.*
import io.github.expressivevulcan.ui.components.Prompt
import io.github.expressivevulcan.ui.components.pageSides
import io.github.expressivevulcan.ui.components.pickedInk
import io.github.expressivevulcan.ui.components.rowFill
import io.github.expressivevulcan.ui.components.windowSize
import io.github.expressivevulcan.ui.format.shortDate
import io.github.expressivevulcan.ui.home.reviewKey
import io.github.expressivevulcan.ui.theme.AppSpring
import java.net.URI
import java.time.LocalDate

@Composable
internal fun SchoolScreen(onOpen: (SchoolPage) -> Unit, onBack: () -> Unit, open: String? = null) {
    SubPageScaffold(stringResource(R.string.journal_school), onBack) {
        LazyColumn(contentPadding = pageContentPadding(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            val pages = SchoolPage.entries.filter { it != SchoolPage.Homework }
            itemsIndexed(pages) { index, page ->
                GroupRow(rowPosition(index, pages.size), { onOpen(page) }, stringResource(page.title),
                    leading = { RowIcon(page.icon) },
                    containerColor = rowFill(page.name == open), titleColor = pickedInk(page.name == open))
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
                Modifier.padding(pageSides(bottom = 12.dp)),
                fieldModifier = Modifier.testTag("journal_search"),
            )
        }),
    ) {
        RefreshablePage(loading, { shelf?.let(controller::refresh) }, enabled = shelf != null) {
            LazyColumn(state = list, modifier = Modifier.fillMaxSize()
                .swipeStep(Orientation.Horizontal, shelf != null && shelf != Shelf.Announcements) { step ->
                    val next = (filter + step).coerceIn(0, 2)
                    if (next != filter) {
                        filter = next
                        list.requestScrollToItem(0)
                    }
                }, contentPadding = pageContentPadding(),
                verticalArrangement = Arrangement.spacedBy(3.dp)) {
                when (page) {
                    SchoolPage.Surveys -> item {
                        val link = account?.questionnaireRoot?.takeIf(::safeLink)
                        if (link == null) {
                            EmptyState(stringResource(R.string.journal_no_survey), page.icon, Modifier.fillParentMaxHeight())
                        } else {
                            // At least the page's height, to sit in its middle, and more on a short one, where it scrolls.
                            val padding = pageContentPadding()
                            val room = windowSize().height - padding.calculateTopPadding() - padding.calculateBottomPadding()
                            Column(Modifier.fillMaxWidth().heightIn(min = room), horizontalAlignment = Alignment.CenterHorizontally,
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
                                subtitle = listOfNotNull(row.comment, row.teacherName).joinToString("\n"),
                                trailing = row.createdAt?.let { date -> ({
                                    Text(shortDate(date), Modifier.widthIn(max = 106.dp),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }) },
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
                                val first = index == 0 || date != shown[index - 1].date
                                val last = index == shown.lastIndex || date != shown[index + 1].date
                                if (date != null && first) SectionLabel(shortDate(date),
                                    Modifier.padding(bottom = 6.dp).semantics { heading() })
                                val position = when {
                                    first && last -> RowPosition.Only
                                    first -> RowPosition.First
                                    last -> RowPosition.Last
                                    else -> RowPosition.Middle
                                }
                                BulletinCard(row, page, position, done, today) { controller.flag("done:${row.id}", !done) }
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
            FilterPill(index == filter, icon, label, compact, { choose(index) })
        }
    }
}

@Composable
internal fun BulletinCard(
    row: JournalEntry,
    page: SchoolPage,
    position: RowPosition,
    done: Boolean,
    today: LocalDate,
    toggle: () -> Unit,
) {
    val homework = page == SchoolPage.Homework
    val colors = MaterialTheme.colorScheme
    val overdue = homework && !done && (row.homework?.deadline ?: row.date)?.isBefore(today) == true
    var expanded by rememberSaveable { mutableStateOf(false) }
    val hasContent = homework || row.body.isNotBlank() || row.attachments.isNotEmpty()
    val preview = remember(row.body, homework) { if (homework) plainMessage(row.body).trim() else "" }
    ExpandingCard(position, expanded, header = {
        val details = listOf(row.time, row.detail).filter(String::isNotBlank).joinToString(" · ")
        GroupRow(
            position = if (expanded) RowPosition.Only else position,
            onClick = if (hasContent) ({ expanded = !expanded }) else null,
            title = row.title.ifBlank { stringResource(page.title) },
            titleDecoration = if (done) TextDecoration.LineThrough else null,
            subtitle = details.takeIf(String::isNotBlank),
            statusLine = if (overdue) stringResource(R.string.journal_overdue) else null,
            indicator = if (hasContent) RowIndicator.Expand(expanded) else RowIndicator.None,
            containerColor = Color.Transparent,
            leading = {
                if (homework) {
                    IconToggleButton(done, { toggle() }) {
                        Icon(painterResource(if (done) R.drawable.ic_check_circle_fill else R.drawable.ic_radio_button_unchecked),
                            stringResource(if (done) R.string.journal_todo else R.string.journal_done),
                            tint = if (overdue) colors.error else colors.primary)
                    }
                } else RowIcon(page.icon)
            },
        )
        AnimatedVisibility(
            visible = !expanded && preview.isNotEmpty() && !done,
            enter = expandVertically(AppSpring.view(), expandFrom = Alignment.Top) + fadeIn(AppSpring.stackFade()),
            exit = shrinkVertically(AppSpring.popAway(), shrinkTowards = Alignment.Top) + fadeOut(AppSpring.stackFade()),
        ) {
            Text(preview, Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 12.dp)
                .clickable { expanded = true }, style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }) {
        CardDivider()
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (homework) {
                val info = row.homework
                info?.subject?.let { HomeworkField(R.string.grades_subject, it) }
                info?.createdAt?.let { HomeworkField(R.string.journal_created, shortDate(it.toLocalDate()) + " · " + it.toLocalTime().toString().take(5)) }
                info?.assignedOn?.let { HomeworkField(R.string.journal_assigned, shortDate(it)) }
                (info?.deadline ?: row.date?.takeIf { info == null })?.let { HomeworkField(R.string.journal_deadline, shortDate(it)) }
                if (row.body.isNotBlank()) Text(stringResource(R.string.journal_instructions),
                    style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
            }
            EntryBody(row)
            if (homework) {
                val answer = row.homework?.answerAt
                if (answer != null) HomeworkField(R.string.journal_answered,
                    shortDate(answer.toLocalDate()) + " · " + answer.toLocalTime().toString().take(5))
                else JournalInfo(if (row.answerRequired) R.string.journal_answer else R.string.journal_no_reply)
            }
        }
    }
}

@Composable
private fun HomeworkField(label: Int, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(1.25f), style = MaterialTheme.typography.bodyMedium,
            textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}

@Composable
internal fun JustifyDialog(controller: JournalController) {
    val row = controller.request ?: return
    var reason by remember(row) { mutableStateOf("") }
    val busy = controller.submitting
    Prompt(
        title = stringResource(R.string.journal_justify),
        action = stringResource(R.string.journal_send),
        onCancel = { controller.request = null },
        onConfirm = { controller.justify(reason) },
        enabled = reason.isNotBlank(),
        busy = busy,
    ) {
        OutlinedTextField(reason, { reason = it }, Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.journal_reason)) }, minLines = 3, maxLines = 6, enabled = !busy)
        if (controller.requestFailed) Hint(stringResource(R.string.journal_justify_error), true)
        if (busy) LinearProgressIndicator()
    }
}
