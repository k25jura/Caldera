package io.github.expressivevulcan.ui.home

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.YearMonth

data class MonthLoads(val loaded: Set<YearMonth> = emptySet(), val failed: Set<YearMonth> = emptySet())

class MonthLoader(
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher,
    private val load: suspend (YearMonth) -> Boolean,
) {
    private val state = MutableStateFlow(MonthLoads())
    private var shown: YearMonth? = null
    private var running: Job? = null
    private var year: List<YearMonth> = emptyList()
    private var runningYear: Job? = null

    val loads: StateFlow<MonthLoads> = state.asStateFlow()

    /** Only the shown month matters, so a stalled load of a month left behind can't hold anything up. */
    fun show(month: YearMonth) {
        if (month == shown && running?.isActive == true) return
        shown = month
        running?.cancel()
        if (month in state.value.loaded) return
        running = scope.launch(dispatcher) { fetch(month) }
    }

    /** One after another and apart from [show], so the whole year can fill in behind the month on show. */
    fun showAll(months: List<YearMonth>) {
        year = months
        if (runningYear?.isActive == true) return
        runningYear = scope.launch(dispatcher) {
            months.filterNot { it in state.value.loaded }.forEach { fetch(it) }
        }
    }

    private suspend fun fetch(month: YearMonth) {
        val loaded = load(month)
        state.update { months ->
            if (loaded) {
                months.copy(loaded = months.loaded + month, failed = months.failed - month)
            } else {
                months.copy(failed = months.failed + month)
            }
        }
    }

    fun cancel() {
        running?.cancel()
        runningYear?.cancel()
    }

    fun reload() {
        cancel()
        state.value = MonthLoads()
        shown?.let(::show)
        if (year.isNotEmpty()) showAll(year)
    }
}
