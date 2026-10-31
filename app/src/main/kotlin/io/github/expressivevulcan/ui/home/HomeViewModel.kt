package io.github.expressivevulcan.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.expressivevulcan.AppContainer
import io.github.expressivevulcan.data.db.AccountEntity
import io.github.expressivevulcan.data.db.AttendanceEntity
import io.github.expressivevulcan.data.db.ExamEntity
import io.github.expressivevulcan.data.db.GradeEntity
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.PeriodEntity
import io.github.expressivevulcan.data.db.SyncStatusEntity
import io.github.expressivevulcan.ui.attendance.AttendanceUiState
import io.github.expressivevulcan.ui.attendance.attendanceUiState
import io.github.expressivevulcan.ui.grades.GradesUiState
import io.github.expressivevulcan.ui.grades.gradesUiState
import io.github.expressivevulcan.ui.shell.ShellUiState
import io.github.expressivevulcan.ui.shell.shellUiState
import io.github.expressivevulcan.ui.tests.TestsUiState
import io.github.expressivevulcan.ui.tests.testsUiState
import io.github.expressivevulcan.ui.timetable.TimetableUiState
import io.github.expressivevulcan.ui.timetable.timetableUiState
import io.github.expressivevulcan.ui.today.TodayUiState
import io.github.expressivevulcan.ui.today.todayUiState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.temporal.TemporalAdjusters

data class HomeUiState(
    val shell: ShellUiState,
    val term: PeriodEntity?,
    val today: TodayUiState,
    val grades: GradesUiState,
    val timetable: TimetableUiState,
    val attendance: AttendanceUiState,
    val tests: TestsUiState,
)

sealed interface HomeEvent {
    data object Refresh : HomeEvent
    data object SignOut : HomeEvent
}

class HomeViewModel(private val container: AppContainer) : ViewModel() {

    private val repository = container.repository

    private val now: StateFlow<LocalDateTime> = minuteTicks(container.clock)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), LocalDateTime.now(container.clock))

    // Follows the date, so leaving the app open over a weekend still reads the right fortnight.
    @OptIn(ExperimentalCoroutinesApi::class)
    private val lessons = now
        .map { it.toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }
        .distinctUntilChanged()
        .flatMapLatest { monday -> repository.lessons(monday, monday.plusDays(TIMETABLE_DAYS - 1)) }

    private val accountTermAndExams = combine(repository.account, repository.currentPeriod, repository.exams, ::Triple)

    private val rows = combine(
        accountTermAndExams,
        repository.grades,
        lessons,
        repository.attendance,
        repository.syncStatus,
    ) { (account, term, exams), grades, lessons, attendance, statuses ->
        Rows(account, term, exams, grades, lessons, attendance, statuses)
    }

    /** Null only before the first read from Room or just after signing out. */
    val state: StateFlow<HomeUiState?> =
        combine(rows, repository.isSyncing, now) { rows, isSyncing, now ->
            rows.account?.let { account ->
                HomeUiState(
                    shell = shellUiState(account, rows.statuses, isSyncing),
                    term = rows.term,
                    today = todayUiState(rows.lessons, rows.grades, now),
                    grades = gradesUiState(rows.grades),
                    timetable = timetableUiState(rows.lessons, now.toLocalDate()),
                    attendance = attendanceUiState(rows.attendance, rows.term),
                    tests = testsUiState(rows.exams, now.toLocalDate()),
                )
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    /** Runs every time the app comes to the front, not just when this ViewModel is created. */
    fun onAppOpened() {
        viewModelScope.launch {
            val syncOnOpen = container.settings.settings.first().syncOnOpen
            when (openSync(syncOnOpen, repository.syncStatus.first())) {
                OpenSync.Now -> container.sync.requestSync()
                OpenSync.IfDue -> container.sync.requestSyncIfDue()
                OpenSync.None -> Unit
            }
        }
    }

    fun onEvent(event: HomeEvent) {
        when (event) {
            HomeEvent.Refresh -> container.sync.requestSync()
            HomeEvent.SignOut -> container.sync.signOut()
        }
    }

    private data class Rows(
        val account: AccountEntity?,
        val term: PeriodEntity?,
        val exams: List<ExamEntity>,
        val grades: List<GradeEntity>,
        val lessons: List<LessonEntity>,
        val attendance: List<AttendanceEntity>,
        val statuses: List<SyncStatusEntity>,
    )

    private companion object {
        const val TIMETABLE_DAYS = 14L
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
