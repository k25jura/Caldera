package io.github.expressivevulcan.ui.timetable

import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.isStruckOut
import io.github.expressivevulcan.data.db.title
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.rowPosition
import io.github.expressivevulcan.ui.components.trackBounds
import io.github.expressivevulcan.ui.format.lessonStatusLine
import io.github.expressivevulcan.ui.format.lessonTimeRoom
import io.github.expressivevulcan.ui.format.shortDate

/**
 * A lesson as the Timetable and Today list it. [isFinished] plains a change that is over, and [showCheck]
 * adds the tick for a lesson with attendance. [showDate] puts the date before the time, for lists across days.
 */
@Composable
fun LessonRow(
    lesson: LessonEntity,
    isFinished: Boolean,
    index: Int,
    count: Int,
    onOpen: (Rect) -> Unit,
    modifier: Modifier = Modifier,
    showDate: Boolean = false,
    showCheck: Boolean = false,
) {
    val bounds = remember { mutableStateOf(Rect.Zero) }
    val colors = lessonColors(lessonTint(lesson, isFinished))
    GroupRow(
        position = rowPosition(index, count),
        onClick = { onOpen(bounds.value) },
        title = lesson.title.orEmpty(),
        subtitle = listOfNotNull(shortDate(lesson.date).takeIf { showDate }, lessonTimeRoom(lesson)).joinToString(", ").ifEmpty { null },
        statusLine = lessonStatusLine(lesson, isFinished),
        titleDecoration = if (lesson.isStruckOut) TextDecoration.LineThrough else null,
        containerColor = colors.container,
        titleColor = colors.title,
        statusColor = colors.status,
        leading = { LessonGlyph(lesson) },
        trailing = if (showCheck) {
            {
                Icon(
                    painter = painterResource(R.drawable.ic_check_circle),
                    contentDescription = stringResource(R.string.lesson_finished),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        } else {
            null
        },
        modifier = modifier.trackBounds(bounds),
    )
}
