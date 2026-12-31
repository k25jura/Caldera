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
            val missing = months.filterNot { it in state.value.loaded }
            var failures = 0
            missing.forEachIndexed { index, month ->
                failures = if (fetch(month)) 0 else failures + 1
                // One month can be refused alone. Two in a row is a server that is down, and each further try holds up the syncs.
                if (failures == GIVE_UP_AFTER) {
                    state.update { it.copy(failed = it.failed + missing.drop(index + 1)) }
                    return@launch
                }
            }
        }
    }

    private suspend fun fetch(month: YearMonth): Boolean {
        val loaded = load(month)
        state.update { months ->
            if (loaded) {
                months.copy(loaded = months.loaded + month, failed = months.failed - month)
            } else {
                months.copy(failed = months.failed + month)
            }
        }
        return loaded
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

    private companion object {
        const val GIVE_UP_AFTER = 2
    }
}
