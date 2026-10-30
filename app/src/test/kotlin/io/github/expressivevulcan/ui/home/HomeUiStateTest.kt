package io.github.expressivevulcan.ui.home

import io.github.expressivevulcan.data.db.AccountEntity
import io.github.expressivevulcan.data.db.AttendanceEntity
import io.github.expressivevulcan.data.db.AttendanceStatus
import io.github.expressivevulcan.data.db.GradeEntity
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.data.db.SyncDomain
import io.github.expressivevulcan.data.db.SyncFailure
import io.github.expressivevulcan.data.db.SyncStatusEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class HomeUiStateTest {

    private val today = LocalDate.of(2026, 10, 29)
    private val account = AccountEntity(
        pupilId = 1,
        pupilName = "Jan Kowalski",
        schoolName = "SP 1",
        classDisplay = "3A",
        unitId = 1,
        unitSymbol = "1",
        restUrl = "",
        tenantUrl = "",
        isSample = false,
    )

    private fun grade(id: Int, subject: String) = GradeEntity(
        id = id,
        periodId = 1,
        subjectId = 1,
        subjectName = subject,
        content = "5",
        value = 5.0,
        weight = 1.0,
        columnName = "K",
        categoryName = null,
        comment = null,
        teacherName = null,
        createdAt = today,
    )

    private fun lesson(id: Int, date: LocalDate) = LessonEntity(
        id = id,
        date = date,
        startTime = LocalTime.of(8, 0),
        endTime = LocalTime.of(8, 45),
        position = id,
        subjectName = "Matematyka",
        teacherName = null,
        room = null,
        groupName = null,
        status = LessonStatus.Planned,
        note = null,
    )

    private fun presence(id: Int, status: AttendanceStatus, date: LocalDate = today) = AttendanceEntity(
        id = id,
        date = date,
        lessonNumber = id,
        subjectName = "Matematyka",
        topic = null,
        teacherName = null,
        presenceName = null,
        presenceSymbol = null,
        status = status,
    )

    private fun state(
        grades: List<GradeEntity> = emptyList(),
        lessons: List<LessonEntity> = emptyList(),
        attendance: List<AttendanceEntity> = emptyList(),
        statuses: List<SyncStatusEntity> = emptyList(),
        selectedDate: LocalDate? = null,
    ) = homeUiState(account, grades, lessons, attendance, statuses, isSyncing = false, selectedDate, today)

    @Test
    fun `subjects sort in polish alphabetical order`() {
        val names = state(grades = listOf(grade(1, "Zajęcia"), grade(2, "Łacina"), grade(3, "Matematyka"), grade(4, "Język")))
            .subjects.map { it.name }

        assertEquals(listOf("Język", "Łacina", "Matematyka", "Zajęcia"), names)
    }

    @Test
    fun `grades stay grouped under one subject in the order room gave them`() {
        val subject = state(grades = listOf(grade(7, "Fizyka"), grade(3, "Fizyka"))).subjects.single()

        assertEquals(listOf(7, 3), subject.grades.map { it.id })
    }

    @Test
    fun `today is selected when it has lessons`() {
        val state = state(lessons = listOf(lesson(1, today.minusDays(1)), lesson(2, today)))

        assertEquals(today, state.selectedDay?.date)
        assertEquals(listOf(today.minusDays(1), today), state.days.map { it.date })
    }

    @Test
    fun `on a day without lessons the next school day is selected`() {
        val saturday = LocalDate.of(2026, 10, 31)
        val monday = LocalDate.of(2026, 11, 2)
        val state = homeUiState(
            account,
            emptyList(),
            listOf(lesson(1, LocalDate.of(2026, 10, 30)), lesson(2, monday)),
            emptyList(),
            emptyList(),
            isSyncing = false,
            selectedDate = null,
            today = saturday,
        )

        assertEquals(monday, state.selectedDay?.date)
    }

    @Test
    fun `after the last lesson in the window the final day is selected`() {
        val state = state(lessons = listOf(lesson(1, today.minusDays(3))))

        assertEquals(today.minusDays(3), state.selectedDay?.date)
    }

    @Test
    fun `a day the pupil picked wins over today`() {
        val tomorrow = today.plusDays(1)

        val state = state(lessons = listOf(lesson(1, today), lesson(2, tomorrow)), selectedDate = tomorrow)

        assertEquals(tomorrow, state.selectedDay?.date)
    }

    @Test
    fun `no lessons means no selected day`() {
        assertNull(state().selectedDay)
    }

    @Test
    fun `attendance percent counts lates as present and skips unmarked and unknown lessons`() {
        val summary = state(
            attendance = listOf(
                presence(1, AttendanceStatus.Present),
                presence(2, AttendanceStatus.Present),
                presence(3, AttendanceStatus.Late),
                presence(4, AttendanceStatus.Absent),
                presence(5, AttendanceStatus.Excused),
                presence(6, AttendanceStatus.Unmarked),
                presence(7, AttendanceStatus.Other),
            ),
        ).attendance

        assertEquals(60.0, summary.percent!!, 0.001)
        assertEquals(2, summary.present)
        assertEquals(1, summary.late)
        assertEquals(1, summary.absent)
        assertEquals(1, summary.excused)
    }

    @Test
    fun `attendance percent is unknown rather than zero when nothing is marked`() {
        assertNull(state(attendance = listOf(presence(1, AttendanceStatus.Unmarked))).attendance.percent)
    }

    @Test
    fun `attendance groups by day newest first as room ordered it`() {
        val days = state(
            attendance = listOf(presence(1, AttendanceStatus.Present), presence(2, AttendanceStatus.Present, today.minusDays(1))),
        ).attendance.days

        assertEquals(listOf(today, today.minusDays(1)), days.map { it.date })
    }

    private fun status(domain: SyncDomain, at: String?, failure: SyncFailure? = null) =
        SyncStatusEntity(domain, at?.let(Instant::parse), failure, null)

    @Test
    fun `last synced reports the oldest domain so the label never overstates freshness`() {
        val state = state(
            statuses = listOf(
                status(SyncDomain.Grades, "2026-10-29T06:30:00Z"),
                status(SyncDomain.Timetable, "2026-10-29T05:00:00Z"),
                status(SyncDomain.Attendance, "2026-10-29T06:30:00Z"),
            ),
        )

        assertEquals(Instant.parse("2026-10-29T05:00:00Z"), state.lastSyncedAt)
    }

    @Test
    fun `a domain that never synced leaves last synced unknown`() {
        val state = state(statuses = listOf(status(SyncDomain.Grades, "2026-10-29T06:30:00Z"), status(SyncDomain.Timetable, null)))

        assertNull(state.lastSyncedAt)
    }

    @Test
    fun `the failure the pupil must act on outranks a passing network blip`() {
        val state = state(
            statuses = listOf(
                status(SyncDomain.Grades, null, SyncFailure.Network),
                status(SyncDomain.Timetable, null, SyncFailure.DeviceNotPaired),
            ),
        )

        assertEquals(SyncFailure.DeviceNotPaired, state.failure)
    }
}
