package io.github.expressivevulcan.ui.timetable

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.ui.theme.LocalAppTokens

enum class LessonTint { None, Cancelled, Changed }

/** Cancelled lessons are red, upcoming changes amber, and a finished change looks like any lesson. A trip is neither. */
fun lessonTint(lesson: LessonEntity, isComplete: Boolean): LessonTint = when {
    lesson.tripName != null -> LessonTint.None
    else -> when (lesson.status) {
        LessonStatus.Cancelled, LessonStatus.Moved -> LessonTint.Cancelled
        LessonStatus.Substituted, LessonStatus.MovedHere, LessonStatus.Changed ->
            if (isComplete) LessonTint.None else LessonTint.Changed
        LessonStatus.Planned -> LessonTint.None
    }
}

/** The colours a lesson row takes from its [LessonTint]. */
data class LessonColors(val container: Color, val title: Color, val status: Color)

@Composable
fun lessonColors(tint: LessonTint): LessonColors {
    val scheme = MaterialTheme.colorScheme
    val tokens = LocalAppTokens.current
    return when (tint) {
        LessonTint.None -> LessonColors(scheme.surfaceContainerHigh, scheme.onSurface, scheme.onSurfaceVariant)
        LessonTint.Cancelled -> LessonColors(scheme.errorContainer, scheme.onErrorContainer, scheme.error)
        LessonTint.Changed -> LessonColors(tokens.changeContainer, tokens.onChangeContainer, tokens.onChangeContainer)
    }
}
