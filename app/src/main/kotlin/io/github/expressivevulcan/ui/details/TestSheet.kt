package io.github.expressivevulcan.ui.details

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.res.stringResource
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.ExamEntity
import io.github.expressivevulcan.ui.components.DetailRow
import io.github.expressivevulcan.ui.components.DetailSheet
import io.github.expressivevulcan.ui.format.shortDate

@Composable
fun TestSheet(exam: ExamEntity, anchor: Rect, onDismiss: () -> Unit) {
    DetailSheet(
        anchor = anchor,
        title = exam.subjectName,
        subtitle = null,
        rows = listOfNotNull(
            exam.type.takeIf { it.isNotBlank() }?.let { DetailRow(stringResource(R.string.detail_category), it) },
            DetailRow(stringResource(R.string.detail_test_date), shortDate(exam.deadline)),
            exam.description.takeIf { it.isNotBlank() }?.let { DetailRow(stringResource(R.string.detail_description), it) },
            exam.teacherName?.takeIf { it.isNotBlank() }?.let { DetailRow(stringResource(R.string.detail_added_by), it) },
            exam.createdAt?.let { DetailRow(stringResource(R.string.detail_added_on), shortDate(it)) },
        ),
        onDismiss = onDismiss,
    )
}
