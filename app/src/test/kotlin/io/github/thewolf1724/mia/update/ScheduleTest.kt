package io.github.thewolf1724.mia.update

import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

class ScheduleTest {
    private fun at(day: Int, hour: Int, minute: Int = 0) = LocalDateTime.of(2026, 1, day, hour, minute)

    @Test fun minorOrMajorChangesAreBig() {
        assertEquals(false, isBigUpdate("0.4.0", "0.4.7"))
        assertEquals(true, isBigUpdate("0.4.7", "0.5.0"))
        assertEquals(true, isBigUpdate("0.9.0", "1.0.0"))
    }

    @Test fun slotsAreAtThreePm() {
        assertEquals(at(9, 15), lastUpdateSlot(at(10, 14, 59)))
        assertEquals(at(10, 15), lastUpdateSlot(at(10, 15)))
        assertEquals(at(10, 15), nextUpdateSlot(at(10, 9)))
        assertEquals(at(11, 15), nextUpdateSlot(at(10, 15)))
    }
}
