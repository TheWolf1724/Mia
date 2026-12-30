package io.github.thewolf1724.mia.ui

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ObservedTest {
    private val d = LocalDate.of(2026, 1, 1)

    @Test fun onlyWhatWasRecorded() {
        val seen = observed(listOf(CycleRow(d, 4, 28), CycleRow(d.plusDays(28), 6, 32), CycleRow(d.plusDays(60), 2, null)), d.plusDays(61))
        assertEquals(30.0, seen.cycle)
        assertEquals(5.0, seen.period, "la regla en curso no cuenta")
        assertEquals(4.0, seen.difference)
    }

    @Test fun nothingIsInvented() {
        val seen = observed(listOf(CycleRow(d, 2, null)), d)
        assertNull(seen.cycle)
        assertNull(seen.period)
        assertNull(seen.difference)
    }
}
