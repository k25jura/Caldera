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

/**
 * A lesson as the Timetable and Today list it. [isFinished] plains a change that is over, and [showCheck]
 * adds the tick for a lesson with attendance. [isCurrent] fills the row with the accent.
 */
@Composable
fun LessonRow(
    lesson: LessonEntity,
    isFinished: Boolean,
    index: Int,
    count: Int,
    onOpen: (Rect) -> Unit,
    modifier: Modifier = Modifier,
    showCheck: Boolean = false,
    unread: Boolean = false,
    isCurrent: Boolean = false,
) {
    val bounds = remember { mutableStateOf(Rect.Zero) }
    val tint = lessonTint(lesson, isFinished, isCurrent)
    val colors = lessonColors(tint)
    GroupRow(
        position = rowPosition(index, count),
        onClick = { onOpen(bounds.value) },
        title = lesson.title.orEmpty(),
        subtitle = lessonTimeRoom(lesson),
        statusLine = lessonStatusLine(lesson, isFinished),
        titleDecoration = if (lesson.isStruckOut) TextDecoration.LineThrough else null,
        containerColor = colors.container,
        titleColor = colors.title,
        statusColor = colors.status,
        detailColor = colors.detail,
        unread = unread,
        leading = { LessonGlyph(lesson, tint) },
        trailing = if (showCheck) {
            {
                Icon(
                    painter = painterResource(R.drawable.ic_check_circle),
                    contentDescription = stringResource(R.string.lesson_finished),
                    tint = if (isCurrent) colors.title else MaterialTheme.colorScheme.primary,
                )
            }
        } else {
            null
        },
        modifier = modifier.trackBounds(bounds),
    )
}
