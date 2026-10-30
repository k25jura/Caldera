package io.github.expressivevulcan.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.expressivevulcan.AppContainer
import io.github.expressivevulcan.data.db.AccountEntity
import io.github.expressivevulcan.data.db.AttendanceEntity
import io.github.expressivevulcan.data.db.GradeEntity
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.SyncStatusEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

class HomeViewModel(private val container: AppContainer) : ViewModel() {

    private val repository = container.repository
    private val selectedDate = MutableStateFlow<LocalDate?>(null)

    private val today: LocalDate
        get() = LocalDate.now(container.clock)

    private val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    private val rows = combine(
        repository.account,
        repository.grades,
        repository.lessons(monday, monday.plusDays(TIMETABLE_DAYS - 1)),
        repository.attendance,
        repository.syncStatus,
    ) { account, grades, lessons, attendance, statuses ->
        Rows(account, grades, lessons, attendance, statuses)
    }

    /** Null only before the first read from Room or just after signing out. */
    val state: StateFlow<HomeUiState?> =
        combine(rows, repository.isSyncing, selectedDate) { rows, isSyncing, selected ->
            rows.account?.let { account ->
                homeUiState(
                    account = account,
                    grades = rows.grades,
                    lessons = rows.lessons,
                    attendance = rows.attendance,
                    statuses = rows.statuses,
                    isSyncing = isSyncing,
                    selectedDate = selected,
                    today = today,
                )
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    init {
        container.requestSync()
    }

    fun onEvent(event: HomeEvent) {
        when (event) {
            HomeEvent.Refresh -> container.requestSync()
            is HomeEvent.SelectDay -> selectedDate.value = event.date
            HomeEvent.SignOut -> viewModelScope.launch { repository.signOut() }
        }
    }

    private data class Rows(
        val account: AccountEntity?,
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
