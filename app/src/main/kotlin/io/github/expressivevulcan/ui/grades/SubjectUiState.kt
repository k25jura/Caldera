package io.github.expressivevulcan.ui.grades

import io.github.expressivevulcan.data.db.GradeEntity

data class SubjectUiState(
    val name: String,
    val termAverage: Double?,
    val yearAverage: Double?,
    val grades: List<GradeEntity>,
    val proposed: String?,
    val final: String?,
)

fun subjectUiState(
    name: String,
    termGrades: List<GradeEntity>,
    allGrades: List<GradeEntity>,
    results: List<TermResult>,
): SubjectUiState {
    val grades = termGrades.filter { it.subjectName == name }
    val result = results.firstOrNull { it.subject == name }
    return SubjectUiState(
        name = name,
        termAverage = subjectAverage(grades),
        yearAverage = subjectAverage(allGrades.filter { it.subjectName == name }),
        grades = grades,
        proposed = result?.proposed,
        final = result?.final,
    )
}
