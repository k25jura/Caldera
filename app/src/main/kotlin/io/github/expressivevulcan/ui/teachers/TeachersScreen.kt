package io.github.expressivevulcan.ui.teachers

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.ui.account.AccountAvatar
import io.github.expressivevulcan.ui.components.EmptyState
import io.github.expressivevulcan.ui.components.GlassActionButton
import io.github.expressivevulcan.ui.components.GlassSearchField
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.PageOverlaySlot
import io.github.expressivevulcan.ui.components.RowIndicator
import io.github.expressivevulcan.ui.components.RowPosition
import io.github.expressivevulcan.ui.components.SectionLabel
import io.github.expressivevulcan.ui.components.SubPageScaffold
import io.github.expressivevulcan.ui.components.pageContentPadding
import io.github.expressivevulcan.ui.components.pageSides
import io.github.expressivevulcan.ui.components.rowPosition
import io.github.expressivevulcan.ui.journal.roleText
import io.github.expressivevulcan.ui.shell.initialsOf

private val RowGap = 5.dp
private val SearchMargin = 12.dp

/** The field, its glass edge and the margin below it, plus the gap above it, so the last row can scroll clear. */
private val ClearOfSearch = 92.dp

// The title and back button keep the default 0, so these put the search between them and the list.
private const val SearchTraversal = 0.5f
private const val ListTraversal = 1f

/**
 * The teachers named on this pupil's lessons and grades, then the rest of the school's staff. A section
 * shows only when it has rows, so a school list that has not synced is never read as an empty school.
 * While [lists] is null, Room has not answered yet and the page shows that it is loading.
 *
 * The search floats in glass at the bottom. It slides away while the list moves down and comes back as
 * soon as it moves up, and it stays while the list is at its top, while it holds a query or has focus.
 */
@Composable
fun TeachersScreen(
    lists: TeacherLists?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onMail: ((String) -> Unit)? = null,
    existing: Set<String> = emptySet(),
    onAdd: ((List<String>) -> Unit)? = null,
) {
    var selected by rememberSaveable { mutableStateOf(listOf<String>()) }
    val picker = if (onAdd == null) null else TeacherSelection(existing, selected) { key ->
        selected = if (key in selected) selected - key else selected + key
    }
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(lists, query) { lists?.search(query) }
    val listState = rememberLazyListState()
    var scrolledAway by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    val atTop by remember { derivedStateOf { !listState.canScrollBackward } }
    val focusManager = LocalFocusManager.current
    // Only scrolling the list actually did counts, so a drag at either end leaves the bar where it is.
    val followScroll = remember(focusManager) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (consumed.y < 0f) {
                    scrolledAway = true
                    // Back closes the keyboard but leaves the field focused; an empty one should not hold the bar up.
                    if (focused && query.isEmpty()) focusManager.clearFocus()
                } else if (consumed.y > 0f) {
                    scrolledAway = false
                }
                return Offset.Zero
            }
        }
    }
    // The keyboard covers the navigation bar, so whichever is taller decides where the bar sits.
    val bottomInsets = WindowInsets.ime.union(WindowInsets.navigationBars)
    val page = pageContentPadding()
    val direction = LocalLayoutDirection.current
    val padding = PaddingValues(
        start = page.calculateStartPadding(direction),
        top = page.calculateTopPadding(),
        end = page.calculateEndPadding(direction),
        bottom = bottomInsets.asPaddingValues().calculateBottomPadding() + ClearOfSearch,
    )
    SubPageScaffold(stringResource(R.string.tab_teachers), onBack, modifier) {
        LazyColumn(
            state = listState,
            contentPadding = padding,
            // Rows sit 3dp apart like every grouped list; the rest is spaced by hand.
            verticalArrangement = Arrangement.spacedBy(3.dp),
            // After the title and the search in TalkBack's order, though the search is drawn later and lower.
            modifier = Modifier
                .fillMaxSize()
                .semantics { traversalIndex = ListTraversal }
                .nestedScroll(followScroll)
                .testTag("teachers_list"),
        ) {
            if (shown == null) {
                item(key = "loading") {
                    Box(Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
                }
                return@LazyColumn
            }
            if (shown.yours.isEmpty() && shown.others.isEmpty()) {
                item {
                    val empty = if (query.isNotBlank()) R.string.journal_no_match else R.string.teachers_none
                    EmptyState(stringResource(empty), R.drawable.ic_person, Modifier.fillParentMaxHeight())
                }
            }
            section(R.string.teachers_yours, "yours", shown.yours, onMail, picker)
            section(R.string.teachers_everyone, "others", shown.others, onMail, picker)
        }
        if (shown != null) {
            val visible = atTop || !scrolledAway || query.isNotEmpty() || focused
            val slide = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
            PageOverlaySlot {
                AnimatedVisibility(
                    visible = visible,
                    enter = slideInVertically(slide) { it },
                    exit = slideOutVertically(slide) { it },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .semantics {
                            isTraversalGroup = true
                            traversalIndex = SearchTraversal
                        },
                ) {
                    Row(
                        Modifier.windowInsetsPadding(bottomInsets.only(WindowInsetsSides.Bottom))
                            .padding(pageSides(bottom = SearchMargin)),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlassSearchField(
                            query, {
                                query = it
                                listState.requestScrollToItem(0)
                            }, stringResource(if (picker == null) R.string.teachers_search else R.string.journal_search),
                            Modifier.weight(1f),
                            fieldModifier = Modifier.testTag("teachers_search").onFocusChanged { focused = it.hasFocus },
                        )
                        if (onAdd != null) {
                            GlassActionButton(
                                { onAdd(selected) },
                                Modifier.heightIn(min = 56.dp),
                                buttonModifier = Modifier.testTag("add_recipients"),
                                enabled = selected.isNotEmpty(),
                            ) {
                                Icon(painterResource(R.drawable.ic_add), null, Modifier.size(20.dp))
                                Text(if (selected.isEmpty()) stringResource(R.string.journal_add)
                                    else stringResource(R.string.journal_add_selected, selected.size),
                                    modifier = Modifier.padding(start = 5.dp)
                                        .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec(), Alignment.CenterStart),
                                    maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class TeacherSelection(
    val existing: Set<String>,
    val selected: List<String>,
    val toggle: (String) -> Unit,
)

private fun LazyListScope.section(title: Int, prefix: String, rows: List<TeacherRow>, onMail: ((String) -> Unit)?, picker: TeacherSelection?) {
    if (rows.isEmpty()) return
    item(key = "$prefix-label") { SectionLabel(stringResource(title), Modifier.padding(top = RowGap)) }
    // Each row is its own item, so a long staff list is composed only as it scrolls into view.
    itemsIndexed(rows, key = { _, teacher -> "$prefix:${teacher.addressKey ?: teacher.name}" }) { index, teacher ->
        TeacherItem(teacher, rowPosition(index, rows.size), onMail, picker)
    }
}

@Composable
private fun TeacherItem(teacher: TeacherRow, position: RowPosition, onMail: ((String) -> Unit)?, picker: TeacherSelection?) {
    val key = teacher.addressKey
    val canAdd = key != null && picker != null && key !in picker.existing
    val checked = key != null && picker != null && (key in picker.existing || key in picker.selected)
    GroupRow(
        position = position,
        onClick = if (canAdd) ({ picker.toggle(key) }) else null,
        containerColor = if (checked) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        title = teacher.name,
        subtitle = teacher.subjects.joinToString(", ").ifEmpty { teacher.role ?: roleText(teacher.mailRole, teacher.pupil) },
        // The name beside it says who it is, so the initials would only be read out twice.
        leading = { AccountAvatar(initialsOf(teacher.name), null, 40.dp, Modifier.clearAndSetSemantics {}) },
        trailing = if (key != null && picker != null) ({
            IconToggleButton(checked, { picker.toggle(key) }, enabled = canAdd) {
                Icon(painterResource(if (checked) R.drawable.ic_check_circle_fill else R.drawable.ic_radio_button_unchecked),
                    stringResource(if (checked) R.string.journal_deselect else R.string.journal_select, teacher.name))
            }
        }) else if (onMail == null) null else ({
            IconButton({ onMail(teacher.name) }) {
                Icon(painterResource(R.drawable.ic_mail), stringResource(R.string.journal_mail_teacher, teacher.name),
                    tint = MaterialTheme.colorScheme.primary)
            }
        }),
        indicator = RowIndicator.None,
    )
}
