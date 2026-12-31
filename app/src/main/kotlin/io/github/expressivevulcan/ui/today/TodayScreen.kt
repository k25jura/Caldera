package io.github.expressivevulcan.ui.today

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.AttendanceEntity
import io.github.expressivevulcan.data.db.ExamEntity
import io.github.expressivevulcan.data.db.GradeEntity
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.title
import io.github.expressivevulcan.ui.calendar.pageJump
import io.github.expressivevulcan.ui.components.GradeText
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.SectionLabel
import io.github.expressivevulcan.ui.components.UnreadDot
import io.github.expressivevulcan.ui.components.firstPaneWidth
import io.github.expressivevulcan.ui.components.rowPosition
import io.github.expressivevulcan.ui.components.trackBounds
import io.github.expressivevulcan.ui.details.LessonSheet
import io.github.expressivevulcan.ui.details.OpenLesson
import io.github.expressivevulcan.ui.details.TestSheet
import io.github.expressivevulcan.ui.details.lessonDetails
import io.github.expressivevulcan.ui.format.attendanceLabel
import io.github.expressivevulcan.ui.format.rememberLocale
import io.github.expressivevulcan.ui.format.shortWeekdayDayMonth
import io.github.expressivevulcan.ui.format.weekdayDayMonth
import io.github.expressivevulcan.ui.format.weekdayName
import io.github.expressivevulcan.ui.home.reviewKey
import io.github.expressivevulcan.ui.theme.AppSpring
import io.github.expressivevulcan.ui.theme.attendanceStyle
import io.github.expressivevulcan.ui.theme.testTypeColor
import io.github.expressivevulcan.ui.timetable.LessonRow
import io.github.expressivevulcan.ui.timetable.isCurrent
import io.github.expressivevulcan.ui.timetable.isFinished
import java.time.LocalDate
import kotlin.math.abs

private data class OpenTest(val exam: ExamEntity, val anchor: Rect)

@Composable
fun TodayScreen(
    state: TodayUiState,
    onOpenGrade: (GradeEntity) -> Unit,
    onMarkAllRead: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onReview: (String) -> Unit = {},
) {
    var savedChip by rememberSaveable { mutableStateOf<TodayChip?>(null) }
    // The chip a tap is sliding to, which leads the pager until it arrives.
    var tapped by remember { mutableStateOf<TodayChip?>(null) }
    var openLesson by remember { mutableStateOf<OpenLesson?>(null) }
    var openTest by remember { mutableStateOf<OpenTest?>(null) }
    val split = firstPaneWidth()
    // Beside the lessons there is room for new grades to stay in sight, unless they are all there is.
    val gradesAside = split != null && TodayChip.NewGrades in state.chips && state.chips.size > 1
    val chips = if (gradesAside) state.chips - TodayChip.NewGrades else state.chips
    val pager = rememberPagerState(chips.indexOf(shownChip(savedChip, chips)).coerceAtLeast(0)) { chips.size.coerceAtLeast(1) }
    val chip = tapped?.takeIf { it in chips } ?: chips.getOrNull(pager.currentPage)
    // Chips come and go, and the pager has to stay on the same chip when they do.
    LaunchedEffect(chips) {
        val page = chips.indexOf(shownChip(savedChip, chips))
        if (page >= 0 && page != pager.currentPage) pager.scrollToPage(page)
    }
    LaunchedEffect(pager.settledPage) {
        if (tapped == null) chips.getOrNull(pager.settledPage)?.let { savedChip = it }
    }
    LaunchedEffect(tapped) {
        val target = tapped ?: return@LaunchedEffect
        try {
            val page = chips.indexOf(target)
            if (page >= 0) {
                if (abs(page - pager.currentPage) > 1) pager.scrollToPage(pageJump(pager.currentPage, page))
                pager.animateScrollToPage(page, animationSpec = AppSpring.page())
                savedChip = target
            }
        } finally {
            if (tapped == target) tapped = null
        }
    }
    val direction = LocalLayoutDirection.current
    val start = contentPadding.calculateStartPadding(direction)
    val end = contentPadding.calculateEndPadding(direction)
    val sides = PaddingValues(start = start, end = end)
    val listPadding = PaddingValues(start = start, end = end, bottom = contentPadding.calculateBottomPadding())

    val onOpenHero: (LessonEntity, Rect) -> Unit = { lesson, anchor -> openLesson = OpenLesson(lessonDetails(lesson, null), anchor) }
    val lists: @Composable (Modifier) -> Unit = { place ->
        Column(
            modifier = place.fillMaxSize().padding(top = contentPadding.calculateTopPadding()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Not scrollable itself, but it hands drags up so a pull to refresh can start on the hero.
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.scrollable(rememberScrollableState { 0f }, Orientation.Vertical),
            ) {
                if (split == null) NextLesson(state, onOpenHero, Modifier.padding(sides))
                // Opens its height as it fades in, so the list below makes room rather than jumping.
                AnimatedVisibility(
                    visible = chips.isNotEmpty(),
                    enter = fadeIn(AppSpring.stackFade()) + expandVertically(AppSpring.view(), expandFrom = Alignment.Top),
                    exit = fadeOut(AppSpring.stackFade()) + shrinkVertically(AppSpring.view(), shrinkTowards = Alignment.Top),
                ) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        ChipRow(state, chips, chip, sides, onSelect = { tapped = it }, modifier = Modifier.weight(1f))
                        AnimatedVisibility(visible = chip == TodayChip.NewGrades) {
                            FilledTonalIconButton(onClick = onMarkAllRead, modifier = Modifier.padding(end = end)) {
                                Icon(painterResource(R.drawable.ic_done_all), stringResource(R.string.journal_read_grades))
                            }
                        }
                    }
                }
            }
            // With no chip the list is empty but still there, so a pull to refresh has something to drag.
            HorizontalPager(state = pager, modifier = Modifier.testTag("today_pages").fillMaxWidth().weight(1f)) { page ->
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = listPadding,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    when (chips.getOrNull(page)) {
                        TodayChip.Lessons -> {
                            val day = state.lessons.first().date
                            if (day != state.date) item { DayHeader(day, state.date) }
                            itemsIndexed(state.lessons) { index, lesson ->
                                val key = lesson.reviewKey()
                                LessonRow(lesson, lesson.isFinished(state.now), index, state.lessons.size,
                                    unread = key in state.unreadChanges, isCurrent = lesson.isCurrent(state.now), onOpen = { anchor ->
                                        openLesson = OpenLesson(lessonDetails(lesson, null), anchor)
                                        if (key in state.unreadChanges) onReview(key)
                                    })
                            }
                        }
                        TodayChip.Tests -> days(state.testDays, state.date) { exam, index, count ->
                            TestRow(exam, index, count, unread = exam.reviewKey() in state.unreadTests) { anchor ->
                                openTest = OpenTest(exam, anchor)
                                onReview(exam.reviewKey())
                            }
                        }
                        TodayChip.NewGrades -> days(state.gradeDays, state.date) { grade, index, count ->
                            GradeRow(grade, index, count, onClick = { onOpenGrade(grade) })
                        }
                        TodayChip.Attendance -> days(state.attendanceDays, state.date) { row, index, count ->
                            AttendanceRow(row, index, count, unread = row.reviewKey() in state.unreadAttendance) { anchor ->
                                val details = state.lessonFor(row)?.let { lessonDetails(it, row) } ?: lessonDetails(row)
                                openLesson = OpenLesson(details, anchor)
                                onReview(row.reviewKey())
                            }
                        }
                        TodayChip.Changes -> days(state.changeDays, state.date) { lesson, index, count ->
                            LessonRow(
                                lesson, lesson.isFinished(state.now), index, count,
                                unread = lesson.reviewKey() in state.unreadChanges,
                                onOpen = { anchor ->
                                    openLesson = OpenLesson(lessonDetails(lesson, null), anchor)
                                    onReview(lesson.reviewKey())
                                },
                            )
                        }
                        null -> Unit
                    }
                }
            }
        }
    }
    if (split == null) lists(modifier) else Row(modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.width(split).fillMaxHeight().testTag("today_now"),
            contentPadding = PaddingValues(start = start, top = contentPadding.calculateTopPadding(), bottom = contentPadding.calculateBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            item(key = "date") { TodayHeading(state) }
            item(key = "lesson") { NextLesson(state, onOpenHero, Modifier.padding(vertical = 8.dp)) }
            if (gradesAside) {
                item(key = "grades") {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        SectionLabel(stringResource(R.string.today_new_grades), Modifier.weight(1f).semantics { heading() })
                        FilledTonalIconButton(onClick = onMarkAllRead) {
                            Icon(painterResource(R.drawable.ic_done_all), stringResource(R.string.journal_read_grades))
                        }
                    }
                }
                val grades = state.gradeDays.flatMap { it.items }
                itemsIndexed(grades, key = { _, grade -> grade.id }) { index, grade ->
                    GradeRow(grade, index, grades.size, onClick = { onOpenGrade(grade) })
                }
            }
        }
        lists(Modifier.weight(1f))
    }
    openLesson?.let { LessonSheet(it.details, it.anchor, onDismiss = { openLesson = null }) }
    openTest?.let { TestSheet(it.exam, it.anchor, onDismiss = { openTest = null }) }
}

/** The date the top bar has upright, with the name of a day off under it. */
@Composable
private fun TodayHeading(state: TodayUiState) {
    val locale = rememberLocale()
    Column(Modifier.padding(horizontal = 6.dp, vertical = 6.dp)) {
        Text(
            weekdayDayMonth(state.date, locale).replaceFirstChar { it.titlecase(locale) },
            Modifier.testTag("page_title").semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
        )
        state.holiday?.let {
            Text(it, Modifier.testTag("page_subtitle"), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Each day's header, then its rows as one group, so a row's index and count are within its day. */
private fun <T> LazyListScope.days(
    days: List<DayGroup<T>>,
    today: LocalDate,
    row: @Composable (item: T, index: Int, count: Int) -> Unit,
) {
    days.forEach { day ->
        item(key = "day-${day.date}") { DayHeader(day.date, today) }
        itemsIndexed(day.items) { index, item -> row(item, index, day.items.size) }
    }
}

/** "Today, Wed 5 Nov", "Tomorrow, Thu 6 Nov", then the date alone. */
@Composable
private fun DayHeader(date: LocalDate, today: LocalDate) {
    val locale = rememberLocale()
    val day = shortWeekdayDayMonth(date, locale)
    val text = when (date) {
        today -> stringResource(R.string.today_header_today, day)
        today.plusDays(1) -> stringResource(R.string.today_header_tomorrow, day)
        else -> day.replaceFirstChar { it.titlecase(locale) }
    }
    SectionLabel(text, Modifier.semantics { heading() })
}

@Composable
internal fun capitalisedWeekday(date: LocalDate): String {
    val locale = rememberLocale()
    return weekdayName(date).replaceFirstChar { it.titlecase(locale) }
}

@Composable
private fun ChipRow(
    state: TodayUiState,
    chips: List<TodayChip>,
    selected: TodayChip?,
    padding: PaddingValues,
    onSelect: (TodayChip) -> Unit,
    modifier: Modifier = Modifier,
) {
    val row = rememberLazyListState()
    LaunchedEffect(selected) {
        val index = chips.indexOf(selected)
        val item = row.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
        val fits = item != null && item.offset >= row.layoutInfo.viewportStartOffset &&
            item.offset + item.size <= row.layoutInfo.viewportEndOffset
        if (index >= 0 && !fits) row.animateScrollToItem(index)
    }
    LazyRow(modifier = modifier, state = row, contentPadding = padding, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(chips, key = { it }) { chip ->
            val scheme = MaterialTheme.colorScheme
            val isSelected = chip == selected
            val spec = MaterialTheme.motionScheme.defaultEffectsSpec<Color>()
            val content by animateColorAsState(if (isSelected) scheme.onPrimary else scheme.onSurfaceVariant, spec)
            val fill by animateColorAsState(if (isSelected) scheme.primary else scheme.surfaceContainerHigh, spec)
            Box(
                contentAlignment = Alignment.CenterEnd,
                modifier = Modifier
                    .animateItem()
                    .testTag("today_chip_${chip.name}")
                    .clip(CircleShape)
                    .drawBehind { drawRect(fill) }
                    .selectable(selected = isSelected, role = Role.Tab) { onSelect(chip) }
                    .padding(horizontal = 14.dp, vertical = 9.dp),
            ) {
                val unread = when (chip) {
                    // New grades say so themselves.
                    TodayChip.Lessons, TodayChip.NewGrades -> false
                    TodayChip.Attendance -> state.unreadAttendance.isNotEmpty()
                    TodayChip.Tests -> state.tests.any { it.reviewKey() in state.unreadTests }
                    TodayChip.Changes -> state.changes.any { it.reviewKey() in state.unreadChanges }
                }
                Text(
                    stringResource(R.string.today_chip, stringResource(chip.label()), state.count(chip)),
                    style = MaterialTheme.typography.labelLarge,
                    color = content,
                    maxLines = 1,
                    modifier = Modifier.padding(end = if (unread) 14.dp else 0.dp),
                )
                if (unread) UnreadDot(color = if (isSelected) scheme.onPrimary else scheme.error)
            }
        }
    }
}

private fun TodayChip.label(): Int = when (this) {
    TodayChip.Lessons -> R.string.today_chip_lessons
    TodayChip.Tests -> R.string.today_chip_tests
    TodayChip.NewGrades -> R.string.today_new_grades
    TodayChip.Attendance -> R.string.today_chip_attendance
    TodayChip.Changes -> R.string.today_chip_changes
}

@Composable
private fun TestRow(exam: ExamEntity, index: Int, count: Int, unread: Boolean, onOpen: (Rect) -> Unit) {
    val bounds = remember { mutableStateOf(Rect.Zero) }
    GroupRow(
        position = rowPosition(index, count),
        onClick = { onOpen(bounds.value) },
        title = exam.subjectName,
        titleColor = testTypeColor(exam.type),
        unread = unread,
        subtitle = exam.description.ifBlank { null },
        modifier = Modifier.trackBounds(bounds),
    )
}

@Composable
private fun GradeRow(grade: GradeEntity, index: Int, count: Int, onClick: () -> Unit) {
    GroupRow(
        position = rowPosition(index, count),
        onClick = onClick,
        title = grade.subjectName,
        subtitle = grade.columnName.ifEmpty { grade.categoryName.orEmpty() }.ifEmpty { null },
        trailing = { GradeText(grade.content, grade.color) },
    )
}

@Composable
private fun AttendanceRow(row: AttendanceEntity, index: Int, count: Int, unread: Boolean, onOpen: (Rect) -> Unit) {
    val style = attendanceStyle(row.status)
    val bounds = remember { mutableStateOf(Rect.Zero) }
    GroupRow(
        position = rowPosition(index, count),
        onClick = { onOpen(bounds.value) },
        title = row.title.orEmpty(),
        unread = unread,
        leading = { Icon(painterResource(style.icon), attendanceLabel(row.status), Modifier.size(28.dp), style.color) },
        modifier = Modifier.trackBounds(bounds),
    )
}
