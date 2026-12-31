package io.github.expressivevulcan.ui.timetable

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.isStruckOut
import io.github.expressivevulcan.ui.components.GlyphTone
import io.github.expressivevulcan.ui.components.RowIcon
import io.github.expressivevulcan.ui.components.RowNumber

/**
 * A lesson's number, or an icon for an event with no time slot, which has no number to show. A change still to
 * come takes the change colour from its [tint], as the row's title does.
 */
@Composable
fun LessonGlyph(lesson: LessonEntity, tint: LessonTint, modifier: Modifier = Modifier) {
    val tone = when {
        lesson.isStruckOut -> GlyphTone.Error
        tint == LessonTint.Current -> GlyphTone.OnAccent
        tint == LessonTint.Changed -> GlyphTone.Change
        else -> GlyphTone.Primary
    }
    if (lesson.startTime == null && lesson.position == 0) {
        RowIcon(R.drawable.ic_schedule, modifier, tone)
    } else {
        RowNumber(lesson.position.toString(), modifier, tone)
    }
}
