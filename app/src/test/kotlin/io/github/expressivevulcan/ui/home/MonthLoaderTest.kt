package io.github.expressivevulcan.ui.home

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

@OptIn(ExperimentalCoroutinesApi::class)
class MonthLoaderTest {

    private val november = YearMonth.of(2026, 11)
    private val december = YearMonth.of(2026, 12)
    private val started = mutableListOf<YearMonth>()
    private val finished = mutableListOf<YearMonth>()
    private var answer: suspend (YearMonth) -> Boolean = { true }

    private fun TestScope.loader() = MonthLoader(backgroundScope, UnconfinedTestDispatcher(testScheduler)) { month ->
        started += month
        answer(month).also { finished += month }
    }

    @Test
    fun `a loaded month is not fetched again`() = runTest {
        val loader = loader()

        loader.show(november)
        loader.show(november)
        loader.show(december)
        loader.show(november)

        assertEquals(listOf(november, december), started)
        assertEquals(setOf(november, december), loader.loads.value.loaded)
    }

    @Test
    fun `a whole year loads alongside the month on show, skipping what is loaded`() = runTest {
        val loader = loader()

        loader.show(november)
        loader.showAll(listOf(november, december))

        assertEquals(listOf(november, december), started)
        assertEquals(setOf(november, december), loader.loads.value.loaded)
    }

    @Test
    fun `a year stops at two failures in a row and marks the rest failed`() = runTest {
        val loader = loader()
        val year = (1L..6L).map { november.plusMonths(it) }
        answer = { it == year[1] }

        loader.showAll(year)

        assertEquals(year.take(4), started)
        assertEquals(setOf(year[1]), loader.loads.value.loaded)
        assertEquals(year.toSet() - year[1], loader.loads.value.failed)
    }

    @Test
    fun `a failed month is marked and fetched again when next shown`() = runTest {
        val loader = loader()
        answer = { false }

        loader.show(november)
        assertTrue(november in loader.loads.value.failed)

        answer = { true }
        loader.show(december)
        loader.show(november)

        assertFalse(november in loader.loads.value.failed)
        assertTrue(november in loader.loads.value.loaded)
    }

    @Test
    fun `showing another month cancels the one still loading`() = runTest {
        val stalled = CompletableDeferred<Boolean>()
        val loader = loader()
        answer = { month -> if (month == november) stalled.await() else true }

        loader.show(november)
        loader.show(december)
        stalled.complete(true)

        assertEquals(listOf(december), finished)
    }

    @Test
    fun `cancelling stops a running load`() = runTest {
        val stalled = CompletableDeferred<Boolean>()
        val loader = loader()
        answer = { stalled.await() }

        loader.show(november)
        loader.cancel()
        stalled.complete(true)

        assertEquals(emptyList<YearMonth>(), finished)
        assertTrue(loader.loads.value.loaded.isEmpty())
    }

    @Test
    fun `reloading forgets every month and fetches the shown one`() = runTest {
        val loader = loader()
        loader.show(december)
        loader.show(november)

        loader.reload()

        assertEquals(listOf(december, november, november), started)
        assertEquals(setOf(november), loader.loads.value.loaded)
    }
}
