package io.github.expressivevulcan.ui.home

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.expressivevulcan.AppContainer
import io.github.expressivevulcan.data.VulcanRepository
import io.github.expressivevulcan.data.db.AccountEntity
import io.github.expressivevulcan.data.db.AttendanceEntity
import io.github.expressivevulcan.data.db.BehaviourGradeEntity
import io.github.expressivevulcan.data.db.DayOffEntity
import io.github.expressivevulcan.data.db.ExamEntity
import io.github.expressivevulcan.data.db.GradeEntity
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.PeriodEntity
import io.github.expressivevulcan.data.CropFrame
import io.github.expressivevulcan.data.db.PresenceMonthEntity
import io.github.expressivevulcan.data.db.SchoolInfoEntity
import io.github.expressivevulcan.data.db.SyncStatusEntity
import io.github.expressivevulcan.data.db.TermSummaryEntity
import io.github.expressivevulcan.ui.attendance.AttendanceUiState
import io.github.expressivevulcan.ui.attendance.attendancePercent
import io.github.expressivevulcan.ui.attendance.attendanceUiState
import io.github.expressivevulcan.ui.attendance.attendanceYear
import io.github.expressivevulcan.ui.calendar.schoolYear
import io.github.expressivevulcan.ui.calendar.termsOfYear
import io.github.expressivevulcan.ui.grades.GradesUiState
import io.github.expressivevulcan.ui.grades.gradesUiState
import io.github.expressivevulcan.ui.shell.ShellUiState
import io.github.expressivevulcan.ui.shell.shellUiState
import io.github.expressivevulcan.ui.shell.withAccounts
import io.github.expressivevulcan.ui.teachers.TeacherLists
import io.github.expressivevulcan.ui.teachers.teacherLists
import io.github.expressivevulcan.ui.tests.TestsUiState
import io.github.expressivevulcan.ui.tests.testsUiState
import io.github.expressivevulcan.ui.timetable.TimetableUiState
import io.github.expressivevulcan.ui.timetable.timetableUiState
import io.github.expressivevulcan.ui.today.TodayUiState
import io.github.expressivevulcan.ui.today.todayUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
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
    val schoolInfo: List<SchoolInfoEntity> = emptyList(),
)

sealed interface HomeEvent {
    data object Refresh : HomeEvent
    /** Carries the account the screen showed, so a switch in between never signs out another. Null is sample data. */
    data class SignOut(val accountId: String?) : HomeEvent
    data class SwitchAccount(val id: String) : HomeEvent
    data class ShowMonth(val month: YearMonth) : HomeEvent
    data class ShowYear(val months: List<YearMonth>) : HomeEvent
    data class SelectTerm(val periodId: Int) : HomeEvent
    data class MarkGradesRead(val ids: Collection<Int>) : HomeEvent
    /** For [accountId], the account the crop page was opened for. [frame] is the circle chosen there; null keeps the centre. */
    data class ChoosePicture(val accountId: String, val uri: Uri, val frame: CropFrame? = null) : HomeEvent
    data object RemovePicture : HomeEvent
}

class HomeViewModel(private val container: AppContainer, private val repository: VulcanRepository) : ViewModel() {

    // False from the moment a switch or sign-out leaves this account. This ViewModel stays in the
    // store after that, so a read on a closed repository must not outlive the account being current.
    private val isCurrent = container.accounts.activeRepository.map { it === repository }.distinctUntilChanged()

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

    @OptIn(ExperimentalCoroutinesApi::class)
    private val luckyNumber = today.flatMapLatest { repository.luckyNumber(it) }

    private val yearRows = combine(repository.allPresenceMonths, repository.allGrades, luckyNumber, repository.schoolInfo) { months, grades, lucky, info ->
        YearRows(months, grades, lucky, info)
    }

    private val rows = combine(accountAndTerm, calendarRows, cached, lessons, yearRows) {
            (account, term), (terms, exams, daysOff), (grades, attendance, statuses), lessons, year ->
        Rows(account, term, terms, exams, daysOff, grades, lessons, attendance, statuses, year.presenceMonths, year.allGrades, year.lucky, year.schoolInfo)
    }

    private val selectedTermId = MutableStateFlow<Int?>(null)

    // A term that disappears can't strand the page: the current one takes over.
    private val selectedTerm = combine(repository.periods, repository.currentPeriod, selectedTermId) { terms, current, id ->
        terms.firstOrNull { it.id == id } ?: current
    }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val termRows = selectedTerm.flatMapLatest { term ->
        if (term == null) {
            flowOf(TermRows())
        } else {
            combine(repository.gradesFor(term.id), repository.termSummaries(term.id), repository.behaviour(term.id)) { grades, summaries, behaviour ->
                TermRows(term, grades, summaries, behaviour)
            }
        }
    }

    private val live = combine(repository.isSyncing, repository.readGrades, ::Pair)

    private val months = MonthLoader(viewModelScope, Dispatchers.Main.immediate, repository::ensureMonth)

    private val currentState =
        combine(rows, live, now, months.loads, termRows) { rows, (isSyncing, read), now, loads, term ->
            rows.account?.let { account ->
                val date = now.toLocalDate()
                val timetable = timetableUiState(
                    lessons = rows.lessons,
                    exams = rows.exams,
                    daysOff = rows.daysOff,
                    range = schoolYear(account, rows.terms, date),
                    today = date,
                    monthsLoaded = loads.loaded,
                    monthsFailed = loads.failed,
                    attendance = rows.attendance,
                    now = now,
                )
                val yearTerms = termsOfYear(rows.terms, timetable.range)
                val yearTermIds = yearTerms.map { it.id }.toSet()
                HomeUiState(
                    shell = shellUiState(account, rows.statuses, isSyncing, hasSchoolInfo = rows.schoolInfo.isNotEmpty()),
                    term = rows.term,
                    today = todayUiState(rows.lessons, rows.grades, rows.exams, rows.attendance, rows.daysOff, rows.lucky, now, read, account.pupilNumber),
                    grades = gradesUiState(
                        grades = term.grades,
                        terms = yearTerms,
                        selectedTerm = term.term,
                        summaries = term.summaries,
                        behaviour = term.behaviour,
                        allGrades = rows.allGrades.filter { it.periodId in yearTermIds },
                        lessons = rows.lessons,
                        read = read,
                        today = date,
                    ),
                    timetable = timetable,
                    attendance = attendanceUiState(
                        rows = rows.attendance,
                        lessons = rows.lessons,
                        daysOff = rows.daysOff,
                        range = timetable.range,
                        today = date,
                        monthsLoaded = loads.loaded,
                        monthsFailed = loads.failed,
                        year = attendanceYear(
                            months = rows.presenceMonths.filter { it.periodId in yearTermIds },
                            term = rows.term,
                            calculated = attendancePercent(rows.attendance, rows.term),
                            rows = rows.attendance,
                            range = timetable.range,
                            loaded = loads.loaded,
                        ),
                    ),
                    tests = testsUiState(rows.exams, timetable.marks, timetable.range, date),
                    schoolInfo = rows.schoolInfo,
                )
            }
        }

    /**
     * Every lesson and grade the account holds, not just this year's, so a teacher from last term still
     * shows. Read only while the Teachers page is open, so Home never waits on it. Null until Room has
     * answered, and again once another account is active.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val teachers: StateFlow<TeacherLists?> = isCurrent
        .flatMapLatest { current ->
            if (current) {
                combine(
                    repository.lessons(EARLIEST_LESSON, LATEST_LESSON),
                    repository.allGrades,
                    repository.teachers,
                    ::teacherLists,
                ).flowOn(Dispatchers.Default)
            } else {
                flowOf(null)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    // Built off the main thread: every month that loads rebuilds all five tabs, and on the main thread that
    // landed in the middle of the calendar's slide as a frozen frame.
    private val accountsAware = combine(currentState, container.accounts.accounts, container.accounts.activeAccountId) { state, stored, activeId ->
        state?.copy(shell = state.shell.withAccounts(stored, activeId))
    }.flowOn(Dispatchers.Default)

    /** Null only before the first read from Room, just after signing out, or once another account is active. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<HomeUiState?> = isCurrent
        .flatMapLatest { current -> if (current) accountsAware else flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    init {
        // A month load holds the sync lock, and signing out of the account left behind would wait for it.
        viewModelScope.launch { isCurrent.collect { current -> if (!current) months.cancel() } }
    }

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
                months.reload()
            }
            is HomeEvent.SignOut -> {
                // A month load holds the sync lock, and sign-out must not wait on a stalled server.
                months.cancel()
                val id = event.accountId
                if (id == null) viewModelScope.launch { container.accounts.leaveSample() } else container.sync.signOut(id)
            }
            is HomeEvent.SwitchAccount -> viewModelScope.launch { container.accounts.switchTo(event.id) }
            is HomeEvent.ShowMonth -> months.show(event.month)
            is HomeEvent.ShowYear -> months.showAll(event.months)
            is HomeEvent.SelectTerm -> selectedTermId.value = event.periodId
            is HomeEvent.MarkGradesRead -> viewModelScope.launch { repository.markGradesRead(event.ids) }
            is HomeEvent.ChoosePicture -> choosePicture(event.accountId, event.uri, event.frame)
            HomeEvent.RemovePicture -> removePicture()
        }
    }

    private val pictureFailed = Channel<Unit>(Channel.BUFFERED)

    /** Fires when a chosen picture could not be used. The picture the account had stays. */
    val pictureFailures: Flow<Unit> = pictureFailed.receiveAsFlow()

    // The account comes with the event, from the page that chose the photo: a switch in the meantime
    // must not move the picture. One signed out by then makes setPicture fail, and the file goes.
    private fun choosePicture(id: String, uri: Uri, frame: CropFrame?) {
        viewModelScope.launch {
            val previous = currentPicture(id)
            val path = container.avatars.save(id, uri, frame)
            if (path == null) {
                pictureFailed.trySend(Unit)
            } else if (!container.accounts.setPicture(id, path)) {
                container.avatars.delete(path)
            } else if (previous != null && previous != path) {
                container.avatars.delete(previous)
            }
        }
    }

    private fun removePicture() {
        val id = container.accounts.activeAccountId.value ?: return
        viewModelScope.launch {
            val previous = currentPicture(id)
            container.accounts.setPicture(id, null)
            previous?.let { container.avatars.delete(it) }
        }
    }

    private suspend fun currentPicture(id: String) =
        container.accounts.accounts.first().firstOrNull { it.id == id }?.picturePath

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
        val presenceMonths: List<PresenceMonthEntity>,
        val allGrades: List<GradeEntity>,
        val lucky: Int?,
        val schoolInfo: List<SchoolInfoEntity>,
    )

    private data class YearRows(
        val presenceMonths: List<PresenceMonthEntity>,
        val allGrades: List<GradeEntity>,
        val lucky: Int?,
        val schoolInfo: List<SchoolInfoEntity>,
    )

    private data class TermRows(
        val term: PeriodEntity? = null,
        val grades: List<GradeEntity> = emptyList(),
        val summaries: List<TermSummaryEntity> = emptyList(),
        val behaviour: List<BehaviourGradeEntity> = emptyList(),
    )

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        val EARLIEST_LESSON: LocalDate = LocalDate.of(2000, 1, 1)
        val LATEST_LESSON: LocalDate = LocalDate.of(2100, 12, 31)
    }
}
