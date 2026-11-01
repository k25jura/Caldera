package io.github.expressivevulcan.ui.timetable

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.takesPlace
import io.github.expressivevulcan.ui.components.GlyphTone
import io.github.expressivevulcan.ui.components.RowIcon
import io.github.expressivevulcan.ui.components.RowNumber

/** A lesson's number, or an icon for an event with no time slot, which has no number to show. */
@Composable
fun LessonGlyph(lesson: LessonEntity, modifier: Modifier = Modifier) {
    val tone = if (lesson.takesPlace || lesson.tripName != null) GlyphTone.Primary else GlyphTone.Error
    if (lesson.startTime == null && lesson.position == 0) {
        RowIcon(R.drawable.ic_schedule, modifier, tone)
    } else {
        RowNumber(lesson.position.toString(), modifier, tone)
    }
}
