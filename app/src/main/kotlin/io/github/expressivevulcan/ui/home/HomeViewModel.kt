package io.github.expressivevulcan.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.expressivevulcan.AppContainer
import io.github.expressivevulcan.data.db.AccountEntity
import io.github.expressivevulcan.data.db.AttendanceEntity
import io.github.expressivevulcan.data.db.DayOffEntity
import io.github.expressivevulcan.data.db.ExamEntity
import io.github.expressivevulcan.data.db.GradeEntity
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.PeriodEntity
import io.github.expressivevulcan.data.db.SyncStatusEntity
import io.github.expressivevulcan.ui.attendance.AttendanceUiState
import io.github.expressivevulcan.ui.attendance.attendanceUiState
import io.github.expressivevulcan.ui.calendar.schoolYear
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.YearMonth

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
    data class ShowMonth(val month: YearMonth) : HomeEvent
}

class HomeViewModel(private val container: AppContainer) : ViewModel() {

    private val repository = container.repository

    private val now: StateFlow<LocalDateTime> = minuteTicks(container.clock)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), LocalDateTime.now(container.clock))

    private val today = now.map { it.toLocalDate() }.distinctUntilChanged()

    // Follows the date and the terms, so leaving the app open past a new term still reads the right year.
    @OptIn(ExperimentalCoroutinesApi::class)
    private val lessons = combine(repository.account, repository.periods, today) { account, terms, date ->
        account?.let { schoolYear(it, terms, date) }
    }
        .distinctUntilChanged()
        .flatMapLatest { year ->
            if (year == null) flowOf(emptyList()) else repository.lessons(year.start, year.endInclusive)
        }

    private val accountAndTerm = combine(repository.account, repository.currentPeriod, ::Pair)
    private val calendarRows = combine(repository.periods, repository.exams, repository.daysOff, ::Triple)
    private val cached = combine(repository.grades, repository.attendance, repository.syncStatus, ::Triple)

    private val rows = combine(accountAndTerm, calendarRows, cached, lessons) {
            (account, term), (terms, exams, daysOff), (grades, attendance, statuses), lessons ->
        Rows(account, term, terms, exams, daysOff, grades, lessons, attendance, statuses)
    }

    private val monthLoads = MutableStateFlow(MonthLoads())
    private val fetchingMonths = mutableSetOf<YearMonth>()
    private var shownMonth: YearMonth? = null

    /** Null only before the first read from Room or just after signing out. */
    val state: StateFlow<HomeUiState?> =
        combine(rows, repository.isSyncing, now, monthLoads) { rows, isSyncing, now, months ->
            rows.account?.let { account ->
                val date = now.toLocalDate()
                HomeUiState(
                    shell = shellUiState(account, rows.statuses, isSyncing),
                    term = rows.term,
                    today = todayUiState(rows.lessons.filter { it.date in date..date.plusDays(UPCOMING_DAYS - 1) }, rows.grades, now),
                    grades = gradesUiState(rows.grades),
                    timetable = timetableUiState(
                        lessons = rows.lessons,
                        exams = rows.exams,
                        daysOff = rows.daysOff,
                        range = schoolYear(account, rows.terms, date),
                        today = date,
                        monthsLoaded = months.loaded,
                        monthsFailed = months.failed,
                    ),
                    attendance = attendanceUiState(rows.attendance, rows.term),
                    tests = testsUiState(rows.exams, date),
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
            HomeEvent.Refresh -> {
                container.sync.requestSync()
                monthLoads.value = MonthLoads()
                shownMonth?.let(::showMonth)
            }
            HomeEvent.SignOut -> {
                monthLoads.value = MonthLoads()
                container.sync.signOut()
            }
            is HomeEvent.ShowMonth -> showMonth(event.month)
        }
    }

    private fun showMonth(month: YearMonth) {
        shownMonth = month
        if (month in monthLoads.value.loaded || !fetchingMonths.add(month)) return
        viewModelScope.launch {
            val loaded = repository.ensureMonth(month)
            fetchingMonths -= month
            monthLoads.update { months ->
                if (loaded) {
                    months.copy(loaded = months.loaded + month, failed = months.failed - month)
                } else {
                    months.copy(failed = months.failed + month)
                }
            }
        }
    }

    private data class MonthLoads(val loaded: Set<YearMonth> = emptySet(), val failed: Set<YearMonth> = emptySet())

    private data class Rows(
        val account: AccountEntity?,
        val term: PeriodEntity?,
        val terms: List<PeriodEntity>,
        val exams: List<ExamEntity>,
        val daysOff: List<DayOffEntity>,
        val grades: List<GradeEntity>,
        val lessons: List<LessonEntity>,
        val attendance: List<AttendanceEntity>,
        val statuses: List<SyncStatusEntity>,
    )

    private companion object {
        const val UPCOMING_DAYS = 14L
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
