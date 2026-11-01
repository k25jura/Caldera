package io.github.expressivevulcan.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.AttendanceEntity
import io.github.expressivevulcan.data.db.ExamEntity
import io.github.expressivevulcan.data.db.GradeEntity
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.takesPlace
import io.github.expressivevulcan.ui.components.GradeText
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.ViewSwitchContent
import io.github.expressivevulcan.ui.components.rowPosition
import io.github.expressivevulcan.ui.components.trackBounds
import io.github.expressivevulcan.ui.details.LessonSheet
import io.github.expressivevulcan.ui.details.OpenLesson
import io.github.expressivevulcan.ui.details.TestSheet
import io.github.expressivevulcan.ui.details.lessonDetails
import io.github.expressivevulcan.ui.format.attendanceLabel
import io.github.expressivevulcan.ui.format.dayMonth
import io.github.expressivevulcan.ui.format.lessonStatusLine
import io.github.expressivevulcan.ui.format.lessonTimeRoom
import io.github.expressivevulcan.ui.format.rememberLocale
import io.github.expressivevulcan.ui.format.shortDate
import io.github.expressivevulcan.ui.format.weekdayName
import io.github.expressivevulcan.ui.theme.attendanceStyle
import io.github.expressivevulcan.ui.theme.testTypeColor
import io.github.expressivevulcan.ui.timetable.LessonGlyph
import io.github.expressivevulcan.ui.timetable.lessonColors
import io.github.expressivevulcan.ui.timetable.lessonTint
import java.time.LocalDate

private val LuckyWidth = 72.dp

private data class OpenTest(val exam: ExamEntity, val anchor: Rect)

@Composable
fun TodayScreen(
    state: TodayUiState,
    onOpenGrade: (GradeEntity) -> Unit,
    onMarkAllRead: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    var savedChip by rememberSaveable { mutableStateOf<TodayChip?>(null) }
    var openLesson by remember { mutableStateOf<OpenLesson?>(null) }
    var openTest by remember { mutableStateOf<OpenTest?>(null) }
    val chips = state.chips
    val chip = shownChip(savedChip, chips)
    val direction = LocalLayoutDirection.current
    val start = contentPadding.calculateStartPadding(direction)
    val end = contentPadding.calculateEndPadding(direction)
    val sides = PaddingValues(start = start, end = end)
    val listPadding = PaddingValues(start = start, end = end, bottom = contentPadding.calculateBottomPadding())

    Column(
        modifier = modifier.fillMaxSize().padding(top = contentPadding.calculateTopPadding()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Not scrollable itself, but it hands drags up so a pull to refresh can start on the hero.
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.scrollable(rememberScrollableState { 0f }, Orientation.Vertical),
        ) {
            Hero(state, Modifier.padding(sides))
            if (chips.isNotEmpty()) {
                ChipRow(state, chips, chip, sides, onSelect = { savedChip = it })
            }
        }
        // With no chip the list is empty but still there, so a pull to refresh has something to drag.
        ViewSwitchContent(chip?.ordinal ?: -1, Modifier.fillMaxWidth().weight(1f)) { shown ->
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = listPadding,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                when (TodayChip.entries.getOrNull(shown)) {
                    TodayChip.Lessons -> itemsIndexed(state.lessons) { index, lesson ->
                        LessonRow(lesson, index, state.lessons.size, showDate = false) { anchor ->
                            openLesson = OpenLesson(lessonDetails(lesson, null), anchor)
                        }
                    }
                    TodayChip.Tests -> itemsIndexed(state.tests) { index, exam ->
                        TestRow(exam, index, state.tests.size) { anchor -> openTest = OpenTest(exam, anchor) }
                    }
                    TodayChip.NewGrades -> {
                        item {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                TextButton(onClick = onMarkAllRead) { Text(stringResource(R.string.today_mark_all_read)) }
                            }
                        }
                        itemsIndexed(state.newGrades) { index, grade ->
                            GradeRow(grade, index, state.newGrades.size, onClick = { onOpenGrade(grade) })
                        }
                    }
                    TodayChip.Attendance -> itemsIndexed(state.attendance) { index, row ->
                        AttendanceRow(row, index, state.attendance.size) { anchor ->
                            val details = state.lessonFor(row)?.let { lessonDetails(it, row) } ?: lessonDetails(row)
                            openLesson = OpenLesson(details, anchor)
                        }
                    }
                    TodayChip.Changes -> itemsIndexed(state.changes) { index, lesson ->
                        LessonRow(lesson, index, state.changes.size, showDate = true) { anchor ->
                            openLesson = OpenLesson(lessonDetails(lesson, null), anchor)
                        }
                    }
                    null -> Unit
                }
            }
        }
    }
    openLesson?.let { LessonSheet(it.details, it.anchor, onDismiss = { openLesson = null }) }
    openTest?.let { TestSheet(it.exam, it.anchor, onDismiss = { openTest = null }) }
}

@Composable
private fun capitalisedWeekday(date: LocalDate): String {
    val locale = rememberLocale()
    return weekdayName(date).replaceFirstChar { it.titlecase(locale) }
}

@Composable
private fun Hero(state: TodayUiState, modifier: Modifier = Modifier) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
    ) {
        Column(Modifier.weight(1f)) {
            val day = capitalisedWeekday(state.date)
            val hero = state.hero
            val next = when (hero) {
                is TodayHero.Next -> hero.lesson
                is TodayHero.Finished -> hero.next
                is TodayHero.NoLessons -> hero.next
                is TodayHero.Holiday -> hero.next
                is TodayHero.Current -> null
                TodayHero.Empty -> null
            }
            when {
                hero is TodayHero.Current -> LessonHero(stringResource(R.string.today_current, day), hero.lesson)
                next != null -> LessonHero(stringResource(R.string.today_next_class, weekdayName(next.date)), next)
                hero is TodayHero.Finished -> DayLine(stringResource(R.string.today_finished, day))
                hero is TodayHero.NoLessons || hero is TodayHero.Holiday -> DayLine(stringResource(R.string.today_no_lessons, day))
                hero == TodayHero.Empty -> Text(
                    text = stringResource(R.string.today_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                else -> Unit
            }
        }
        state.luckyNumber?.let { LuckyNumber(it) }
    }
}

@Composable
private fun DayLine(text: String) {
    Text(text, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun LessonHero(caption: String, lesson: LessonEntity) {
    DayLine(caption)
    Text(
        text = lesson.subjectName.orEmpty(),
        style = MaterialTheme.typography.displaySmall,
        fontWeight = FontWeight.ExtraBold,
        color = MaterialTheme.colorScheme.primary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = 2.dp),
    )
    lessonTimeRoom(lesson)?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
    lessonStatusLine(lesson)?.let { line ->
        Text(
            text = line,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun LuckyNumber(number: Int, modifier: Modifier = Modifier) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier.widthIn(max = LuckyWidth).testTag("lucky_number")) {
        Text(
            text = number.toString(),
            style = MaterialTheme.typography.displayMedium,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
        )
        Text(
            text = stringResource(R.string.today_lucky_number),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ChipRow(
    state: TodayUiState,
    chips: List<TodayChip>,
    selected: TodayChip?,
    padding: PaddingValues,
    onSelect: (TodayChip) -> Unit,
) {
    LazyRow(contentPadding = padding, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(chips) { chip ->
            val scheme = MaterialTheme.colorScheme
            val isSelected = chip == selected
            Text(
                text = stringResource(R.string.today_chip, stringResource(chip.label()), state.count(chip)),
                style = MaterialTheme.typography.labelLarge,
                color = if (isSelected) scheme.onPrimary else scheme.onSurfaceVariant,
                modifier = Modifier
                    .testTag("today_chip_${chip.name}")
                    .clip(CircleShape)
                    .background(if (isSelected) scheme.primary else scheme.surfaceContainerHigh)
                    .clickable(role = Role.Tab) { onSelect(chip) }
                    .padding(horizontal = 14.dp, vertical = 9.dp),
            )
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
private fun LessonRow(lesson: LessonEntity, index: Int, count: Int, showDate: Boolean, onOpen: (Rect) -> Unit) {
    val bounds = remember { mutableStateOf(Rect.Zero) }
    val colors = lessonColors(lessonTint(lesson, isComplete = false))
    GroupRow(
        position = rowPosition(index, count),
        onClick = { onOpen(bounds.value) },
        title = lesson.tripName ?: lesson.subjectName.orEmpty(),
        subtitle = listOfNotNull(shortDate(lesson.date).takeIf { showDate }, lessonTimeRoom(lesson)).joinToString(", ").ifEmpty { null },
        statusLine = lessonStatusLine(lesson, isComplete = false),
        titleDecoration = if (lesson.takesPlace || lesson.tripName != null) null else TextDecoration.LineThrough,
        containerColor = colors.container,
        titleColor = colors.title,
        statusColor = colors.status,
        leading = { LessonGlyph(lesson) },
        modifier = Modifier.trackBounds(bounds),
    )
}

@Composable
private fun TestRow(exam: ExamEntity, index: Int, count: Int, onOpen: (Rect) -> Unit) {
    val bounds = remember { mutableStateOf(Rect.Zero) }
    val date = dayMonth(exam.deadline)
    GroupRow(
        position = rowPosition(index, count),
        onClick = { onOpen(bounds.value) },
        title = exam.subjectName,
        titleColor = testTypeColor(exam.type),
        subtitle = if (exam.description.isBlank()) date else "$date - ${exam.description}",
        modifier = Modifier.trackBounds(bounds),
    )
}

@Composable
private fun GradeRow(grade: GradeEntity, index: Int, count: Int, onClick: () -> Unit) {
    GroupRow(
        position = rowPosition(index, count),
        onClick = onClick,
        title = grade.subjectName,
        subtitle = listOfNotNull(grade.createdAt?.let { dayMonth(it) }, grade.columnName).joinToString(" - "),
        trailing = { GradeText(grade.content, grade.color) },
    )
}

@Composable
private fun AttendanceRow(row: AttendanceEntity, index: Int, count: Int, onOpen: (Rect) -> Unit) {
    val style = attendanceStyle(row.status)
    val bounds = remember { mutableStateOf(Rect.Zero) }
    GroupRow(
        position = rowPosition(index, count),
        onClick = { onOpen(bounds.value) },
        title = row.subjectName.orEmpty(),
        subtitle = shortDate(row.date),
        leading = { Icon(painterResource(style.icon), attendanceLabel(row.status), Modifier.size(28.dp), style.color) },
        modifier = Modifier.trackBounds(bounds),
    )
}
