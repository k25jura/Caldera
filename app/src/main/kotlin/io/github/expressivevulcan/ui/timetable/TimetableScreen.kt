package io.github.expressivevulcan.ui.timetable

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.IconTile
import io.github.expressivevulcan.ui.components.RowGroup
import io.github.expressivevulcan.ui.components.TileTone
import io.github.expressivevulcan.ui.components.pressScale
import io.github.expressivevulcan.ui.components.rowPosition
import io.github.expressivevulcan.ui.format.dayChip
import io.github.expressivevulcan.ui.format.lessonTime
import kotlinx.coroutines.launch

@Composable
fun TimetableScreen(state: TimetableUiState, contentPadding: PaddingValues, modifier: Modifier = Modifier) {
    if (state.days.isEmpty()) {
        Text(
            text = stringResource(R.string.timetable_empty),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.padding(contentPadding).padding(top = 32.dp, start = 10.dp),
        )
        return
    }

    val pager = rememberPagerState(initialPage = state.initialDayIndex) { state.days.size }
    val pills = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val motion = MaterialTheme.motionScheme
    val direction = LocalLayoutDirection.current
    val sidePadding = PaddingValues(
        start = contentPadding.calculateStartPadding(direction),
        end = contentPadding.calculateEndPadding(direction),
    )

    LaunchedEffect(pager.currentPage) { pills.animateScrollToItem((pager.currentPage - 1).coerceAtLeast(0)) }

    // Saved, so recreating the Activity keeps the page the pupil chose. Only a new date moves it.
    val openingDate = state.days.getOrNull(state.initialDayIndex)?.date?.toString()
    var seenOpeningDate by rememberSaveable { mutableStateOf(openingDate) }
    LaunchedEffect(openingDate) {
        if (openingDate != seenOpeningDate) {
            seenOpeningDate = openingDate
            pager.scrollToPage(state.initialDayIndex)
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.fillMaxSize().padding(top = contentPadding.calculateTopPadding()),
    ) {
        LazyRow(
            state = pills,
            contentPadding = sidePadding,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            itemsIndexed(state.days, key = { _, day -> day.date.toEpochDay() }) { index, day ->
                DayPill(
                    label = dayChip(day.date),
                    selected = index == pager.currentPage,
                    onClick = { scope.launch { pager.animateScrollToPage(index, animationSpec = motion.defaultSpatialSpec()) } },
                )
            }
        }
        HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { page ->
            val lessons = state.days[page].lessons
            LazyColumn(
                contentPadding = PaddingValues(
                    start = contentPadding.calculateStartPadding(direction),
                    end = contentPadding.calculateEndPadding(direction),
                    bottom = contentPadding.calculateBottomPadding(),
                ),
                modifier = Modifier.fillMaxSize(),
            ) {
                item {
                    RowGroup {
                        lessons.forEachIndexed { index, lesson -> LessonRow(lesson, index, lessons.size) }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayPill(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val source = remember { MutableInteractionSource() }
    val corner by animateDpAsState(if (selected) 14.dp else 24.dp, motion.fastSpatialSpec())
    val container by animateColorAsState(
        if (selected) scheme.primary else scheme.surfaceContainerHigh,
        motion.defaultEffectsSpec(),
    )
    val content by animateColorAsState(
        if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
        motion.defaultEffectsSpec(),
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .pressScale(source)
            .clip(RoundedCornerShape(corner))
            .background(container)
            .clickable(source, null, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = content)
    }
}

@Composable
private fun LessonRow(lesson: LessonEntity, index: Int, count: Int, modifier: Modifier = Modifier) {
    val cancelled = lesson.status == LessonStatus.Cancelled
    val statusLine = when (lesson.status) {
        LessonStatus.Cancelled -> listOfNotNull(stringResource(R.string.lesson_cancelled), lesson.note).joinToString(": ")
        LessonStatus.Changed -> listOfNotNull(stringResource(R.string.lesson_changed), lesson.note).joinToString(": ")
        LessonStatus.Planned -> null
    }
    GroupRow(
        position = rowPosition(index, count),
        onClick = null,
        title = lesson.subjectName.orEmpty(),
        subtitle = listOfNotNull(lessonTime(lesson.startTime, lesson.endTime), lesson.room, lesson.teacherName)
            .joinToString(" · ")
            .ifEmpty { null },
        statusLine = statusLine,
        titleDecoration = if (cancelled) TextDecoration.LineThrough else null,
        leading = {
            IconTile(
                icon = if (cancelled) R.drawable.ic_event_busy else R.drawable.ic_schedule,
                tone = if (cancelled) TileTone.Error else TileTone.Primary,
            )
        },
        modifier = modifier,
    )
}
