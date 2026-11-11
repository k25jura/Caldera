package io.github.expressivevulcan.ui.today

import io.github.expressivevulcan.ui.TODAY
import io.github.expressivevulcan.ui.grade
import io.github.expressivevulcan.ui.lesson
import org.junit.Assert.assertEquals
import org.junit.Test

class DayGroupsTest {

    @Test
    fun groupsAreInDateOrder() {
        val later = lesson(1, TODAY.plusDays(2))
        val first = lesson(2, TODAY)
        val next = lesson(3, TODAY.plusDays(1))

        val days = groupByDay(listOf(later, first, next), { it.date }, compareBy { it.position })

        assertEquals(listOf(TODAY, TODAY.plusDays(1), TODAY.plusDays(2)), days.map { it.date })
        assertEquals(listOf(listOf(first), listOf(next), listOf(later)), days.map { it.items })
    }

    @Test
    fun itemsKeepTheirOrderWithinADay() {
        val third = lesson(7, TODAY).copy(position = 3)
        val first = lesson(8, TODAY).copy(position = 1)
        val second = lesson(9, TODAY).copy(position = 2)

        val day = groupByDay(listOf(third, first, second), { it.date }, compareBy { it.position }).single()

        assertEquals(listOf(first, second, third), day.items)
    }

    @Test
    fun anItemWithNoDateHasNoDay() {
        val dated = grade(1)
        val undated = grade(2, createdAt = null)

        val days = groupByDay(listOf(dated, undated), { it.createdAt }, compareBy { it.id })

        assertEquals(listOf(DayGroup(TODAY, listOf(dated))), days)
    }

    @Test
    fun newGradesAreNewestFirstWithinADay() {
        val older = grade(1)
        val newer = grade(2)
        val yesterday = grade(3, createdAt = TODAY.minusDays(1))

        val state = todayUiState(emptyList(), listOf(older, yesterday, newer), emptyList(), emptyList(), emptyList(), null, TODAY.atTime(9, 0), emptySet())

        assertEquals(listOf(TODAY, TODAY.minusDays(1)), state.gradeDays.map { it.date })
        assertEquals(listOf(newer, older), state.gradeDays.first().items)
    }
}
