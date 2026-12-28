package io.github.thewolf1724.mia.core

import io.github.thewolf1724.mia.data.Catalog
import io.github.thewolf1724.mia.engine.CyclePredictor
import io.github.thewolf1724.mia.engine.EngineInput
import io.github.thewolf1724.mia.engine.Mode
import io.github.thewolf1724.mia.engine.Period
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OutlookTest {
    // Datos ficticios: cuatro reglas regulares de 28 días.
    private val first = LocalDate.of(2030, 1, 1)
    private val periods = (0..3).map { Period(first.plusDays(28L * it), first.plusDays(28L * it + 4)) }
    private val input = EngineInput(periods)
    private val last = periods.last()
    private val expected = CyclePredictor.predict(input, last.end).upcoming.first().periodStart

    @Test fun expectedIsFixedAtEndOfLastPeriod() {
        for (offset in listOf(-10L, -3L, -1L, 0L, 2L, 7L)) {
            assertEquals(expected, buildOutlook(input, expected.plusDays(offset)).expectedPeriod)
        }
    }

    @Test fun beforeDueDateUiShowsTheSameDateAsReminders() {
        for (offset in 1L..10L) {
            val o = buildOutlook(input, expected.minusDays(offset))
            assertEquals(expected, o.forecast.upcoming.first().periodStart)
            assertEquals(0, o.daysLate)
            assertTrue(expected in o.forecast.upcoming.first().range80)
        }
        assertEquals(0, buildOutlook(input, expected).daysLate)
    }

    @Test fun lateDaysCountFromExpectedAndMatchEngine() {
        val today = expected.plusDays(5)
        val o = buildOutlook(input, today)
        assertEquals(5, o.daysLate)
        assertEquals(5, o.forecast.daysLate)
        assertEquals(CyclePredictor.predict(input, today).daysLate, o.daysLate)
    }

    @Test fun pausedModesHaveNoExpectedDate() {
        val o = buildOutlook(input.copy(mode = Mode.PREGNANCY), expected.plusDays(3))
        assertNull(o.expectedPeriod)
        assertEquals(0, o.daysLate)
    }

    @Test fun spottingIsNotPeriodButOtherFlowsAre() {
        assertFalse("flow_spotting" in Catalog.PERIOD_FLOW_KEYS)
        val flowKeys = Catalog.categories.first { it.key == Keys.FLOW }.options.map { it.key }.toSet()
        assertTrue(flowKeys.containsAll(Catalog.PERIOD_FLOW_KEYS))
    }
}
