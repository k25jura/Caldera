package io.github.expressivevulcan.ui.timetable

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.ui.theme.LocalAppTokens

enum class LessonTint { None, Cancelled, Changed, Current }

/**
 * Cancelled lessons are red, upcoming changes amber, and a finished change looks like any lesson. A trip is neither.
 * The one going on now takes the accent, changed or not.
 */
fun lessonTint(lesson: LessonEntity, isFinished: Boolean, isCurrent: Boolean = false): LessonTint = when {
    isCurrent -> LessonTint.Current
    lesson.tripName != null -> LessonTint.None
    else -> when (lesson.status) {
        LessonStatus.Cancelled, LessonStatus.Moved -> LessonTint.Cancelled
        LessonStatus.Substituted, LessonStatus.MovedHere, LessonStatus.Changed ->
            if (isFinished) LessonTint.None else LessonTint.Changed
        LessonStatus.Planned -> LessonTint.None
    }
}

/** The colours a lesson row takes from its [LessonTint]. */
data class LessonColors(val container: Color, val title: Color, val status: Color, val detail: Color)

@Composable
fun lessonColors(tint: LessonTint): LessonColors {
    val scheme = MaterialTheme.colorScheme
    val tokens = LocalAppTokens.current
    return when (tint) {
        LessonTint.None -> LessonColors(scheme.surfaceContainerHigh, scheme.onSurface, scheme.onSurfaceVariant, scheme.onSurfaceVariant)
        LessonTint.Cancelled -> LessonColors(scheme.errorContainer, scheme.onErrorContainer, scheme.error, scheme.onSurfaceVariant)
        LessonTint.Changed -> LessonColors(tokens.changeContainer, tokens.onChangeContainer, tokens.onChangeContainer, scheme.onSurfaceVariant)
        LessonTint.Current -> LessonColors(scheme.primary, scheme.onPrimary, scheme.onPrimary, scheme.onPrimary.copy(alpha = 0.76f))
    }
}
