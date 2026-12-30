package io.github.thewolf1724.mia.ui

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class PeriodRangesTest {
    private val today = LocalDate.of(2026, 3, 30)
    private fun d(day: Int) = LocalDate.of(2026, 3, day)
    private fun range(from: Int, to: Int) = (from..to).map(::d).toSet()

    private fun tap(days: Set<LocalDate>, day: LocalDate) = togglePeriodDay(days, day, today)

    @Test fun firstTouchMarksOnlyThatDay() {
        assertEquals(range(2, 2), tap(emptySet(), d(2)))
    }

    @Test fun secondTouchCompletesTheRangeInBothDirections() {
        assertEquals(range(2, 8), tap(range(2, 2), d(8)))
        assertEquals(range(2, 8), tap(range(8, 8), d(2)))
        assertEquals(range(2, 15), tap(range(2, 2), d(15)))
    }

    @Test fun farTouchStartsAnotherPeriodAndMarkedDaysAreRemoved() {
        assertEquals(range(2, 2) + range(16, 16), tap(range(2, 2), d(16)))
        assertEquals(range(2, 3), tap(range(2, 4), d(4)))
        assertEquals(range(2, 3), tap(range(2, 3), today.plusDays(1)))
    }
}
