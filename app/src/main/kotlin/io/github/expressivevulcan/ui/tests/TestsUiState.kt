package io.github.expressivevulcan.ui.tests

import io.github.expressivevulcan.data.db.ExamEntity
import java.time.LocalDate

data class TestsDay(val date: LocalDate, val exams: List<ExamEntity>)

data class TestsUiState(val upcoming: List<TestsDay>, val past: List<TestsDay>)

fun testsUiState(exams: List<ExamEntity>, today: LocalDate): TestsUiState {
    val days = exams.groupBy { it.deadline }.map { (date, rows) -> TestsDay(date, rows) }.sortedBy { it.date }
    val (past, upcoming) = days.partition { it.date < today }
    return TestsUiState(upcoming, past.reversed())
}
