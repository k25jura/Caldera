package io.github.expressivevulcan.ui.details

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.res.stringResource
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.ExamEntity
import io.github.expressivevulcan.data.properName
import io.github.expressivevulcan.ui.components.DetailRow
import io.github.expressivevulcan.ui.components.DetailSheet
import io.github.expressivevulcan.ui.format.shortDate
import io.github.expressivevulcan.ui.theme.testTypeColor

@Composable
fun TestSheet(exam: ExamEntity, anchor: Rect, onDismiss: () -> Unit) {
    DetailSheet(
        anchor = anchor,
        title = exam.subjectName,
        subtitle = null,
        rows = listOfNotNull(
            exam.type.takeIf { it.isNotBlank() }?.let { DetailRow(stringResource(R.string.detail_category), it, R.drawable.ic_assignment, testTypeColor(exam.type)) },
            DetailRow(stringResource(R.string.detail_test_date), shortDate(exam.deadline), R.drawable.ic_calendar_month),
            exam.description.takeIf { it.isNotBlank() }?.let { DetailRow(stringResource(R.string.detail_description), it, R.drawable.ic_event_note) },
            exam.teacherName?.takeIf { it.isNotBlank() }?.let { DetailRow(stringResource(R.string.detail_added_by), properName(it), R.drawable.ic_person) },
            exam.createdAt?.let { DetailRow(stringResource(R.string.detail_added_on), shortDate(it), R.drawable.ic_edit) },
        ),
        onDismiss = onDismiss,
    )
}
