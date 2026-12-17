package io.github.expressivevulcan.ui.teachers

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import io.github.expressivevulcan.R
import io.github.expressivevulcan.ui.account.AccountAvatar
import io.github.expressivevulcan.ui.components.GlassSurface
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.LocalPageOverlay
import io.github.expressivevulcan.ui.components.PageOverlaySlot
import io.github.expressivevulcan.ui.components.RowIndicator
import io.github.expressivevulcan.ui.components.RowPosition
import io.github.expressivevulcan.ui.components.ScreenMargin
import io.github.expressivevulcan.ui.components.SectionLabel
import io.github.expressivevulcan.ui.components.SubPageScaffold
import io.github.expressivevulcan.ui.components.pageContentPadding
import io.github.expressivevulcan.ui.components.rowPosition
import io.github.expressivevulcan.ui.shell.initialsOf

private val RowGap = 5.dp
private val SearchMargin = 12.dp
private val SearchShape = RoundedCornerShape(28.dp)

/** The field, its glass edge and the margin below it, plus the gap above it, so the last row can scroll clear. */
private val ClearOfSearch = 92.dp

// The title and back button keep the default 0, so these put the search between them and the list.
private const val SearchTraversal = 0.5f
private const val ListTraversal = 1f

/**
 * The teachers named on this pupil's lessons and grades, then the rest of the school's staff. A section
 * shows only when it has rows, so a school list that has not synced is never read as an empty school.
 * While [lists] is null, Room has not answered yet and the page shows nothing under the title.
 *
 * The search floats in glass at the bottom. It slides away while the list moves down and comes back as
 * soon as it moves up, and it stays while the list is at its top, while it holds a query or has focus.
 */
@Composable
fun TeachersScreen(lists: TeacherLists?, onBack: () -> Unit, modifier: Modifier = Modifier, onMail: ((String) -> Unit)? = null) {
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
            if (shown == null) return@LazyColumn
            if (shown.yours.isEmpty() && shown.others.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.teachers_none),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                    )
                }
            }
            section(R.string.teachers_yours, "yours", shown.yours, onMail)
            section(R.string.teachers_everyone, "others", shown.others, onMail)
        }
        if (shown != null) {
            val visible = atTop || !scrolledAway || query.isNotEmpty() || focused
            val hazeState = LocalPageOverlay.current.hazeState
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
                    SearchBar(
                        query = query,
                        onQueryChange = { query = it },
                        hazeState = hazeState,
                        modifier = Modifier
                            .windowInsetsPadding(bottomInsets)
                            .padding(start = ScreenMargin, end = ScreenMargin, bottom = SearchMargin)
                            .onFocusChanged { focused = it.hasFocus },
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchBar(query: String, onQueryChange: (String) -> Unit, hazeState: HazeState, modifier: Modifier = Modifier) {
    val clear = Color.Transparent
    GlassSurface(hazeState, SearchShape, modifier.fillMaxWidth()) {
        TextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            placeholder = { Text(stringResource(R.string.teachers_search)) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
            // The glass is the field's container, so the field itself draws neither fill nor line.
            colors = TextFieldDefaults.colors(
                focusedContainerColor = clear,
                unfocusedContainerColor = clear,
                focusedIndicatorColor = clear,
                unfocusedIndicatorColor = clear,
            ),
            modifier = Modifier.fillMaxWidth().testTag("teachers_search"),
        )
    }
}

private fun LazyListScope.section(title: Int, prefix: String, rows: List<TeacherRow>, onMail: ((String) -> Unit)?) {
    if (rows.isEmpty()) return
    item(key = "$prefix-label") { SectionLabel(stringResource(title), Modifier.padding(top = RowGap)) }
    // Each row is its own item, so a long staff list is composed only as it scrolls into view.
    itemsIndexed(rows, key = { _, teacher -> "$prefix:${teacher.name}" }) { index, teacher ->
        TeacherItem(teacher, rowPosition(index, rows.size), onMail)
    }
}

@Composable
private fun TeacherItem(teacher: TeacherRow, position: RowPosition, onMail: ((String) -> Unit)?) {
    GroupRow(
        position = position,
        onClick = null,
        title = teacher.name,
        subtitle = teacher.subjects.joinToString(", ").ifEmpty { teacher.role },
        // The name beside it says who it is, so the initials would only be read out twice.
        leading = { AccountAvatar(initialsOf(teacher.name), null, 40.dp, Modifier.clearAndSetSemantics {}) },
        trailing = if (onMail == null) null else ({
            IconButton({ onMail(teacher.name) }) {
                Icon(painterResource(R.drawable.ic_mail), stringResource(R.string.journal_mail_teacher, teacher.name),
                    tint = MaterialTheme.colorScheme.primary)
            }
        }),
        indicator = RowIndicator.None,
    )
}
