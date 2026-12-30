package io.github.thewolf1724.mia.engine

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Solo datos ficticios. */
class MeasuredOvulationTest {
    private val first = LocalDate.of(2026, 1, 1)
    private fun periods(vararg lengths: Int): List<Period> {
        var start = first
        return listOf(Period(start, start.plusDays(3))) + lengths.map {
            start = start.plusDays(it.toLong())
            Period(start, start.plusDays(3))
        }
    }
    private fun between(a: LocalDate, b: LocalDate) = ChronoUnit.DAYS.between(a, b).toInt()

    @Test fun positiveTestCountsTheSameDay() {
        val p = periods(29, 29, 29)
        val today = p.last().start.plusDays(12)
        val f = CyclePredictor.predict(EngineInput(p, lhPositive = setOf(today)), today)
        assertEquals(today.plusDays(1), f.currentOvulation)
    }

    @Test fun lateOvulationMovesTheNextPeriodInsteadOfReportingDelay() {
        val p = periods(29, 29, 29)
        val last = p.last().start
        val test = last.plusDays(22)
        val today = last.plusDays(32)
        val f = CyclePredictor.predict(EngineInput(p, lhPositive = setOf(test)), today)
        val expected = assertNotNull(f.confirmedNext).date
        assertEquals(0, f.daysLate)
        assertTrue(between(test.plusDays(1), expected) in 12..15, "desde la ovulación: $expected")
    }

    @Test fun earlyPositiveIsIgnoredAndTheLastSurgeCounts() {
        val p = periods(29, 29, 29)
        val last = p.last().start
        val tests = setOf(last.plusDays(2), last.plusDays(9), last.plusDays(16), last.plusDays(17))
        val f = CyclePredictor.predict(EngineInput(p, lhPositive = tests), last.plusDays(18))
        assertEquals(last.plusDays(17), f.currentOvulation)
    }

    @Test fun positiveAfterTheExpectedDateDoesNotHideTheDelay() {
        val p = periods(29, 29, 29)
        val last = p.last().start
        val f = CyclePredictor.predict(EngineInput(p, lhPositive = setOf(last.plusDays(33))), last.plusDays(35))
        assertNull(f.confirmedNext)
        assertTrue(f.daysLate > 0)
        assertTrue(f.notices.any { "embarazo" in it })
    }

    @Test fun widerMarginNeverExceedsTheOuterOne() {
        val p = periods(*IntArray(20) { 29 })
        val next = CyclePredictor.predict(EngineInput(p), p.last().start.plusDays(5)).upcoming.first()
        assertTrue(next.range95.from < next.range80.from || next.range95.to >= next.range80.to)
    }

    @Test fun calendarOvulationUsesReferenceLutealPhase() {
        val p = periods(29, 29, 29, 29, 29, 29)
        val f = CyclePredictor.predict(EngineInput(p), p.last().start.plusDays(5))
        assertNull(f.confirmedNext)
        assertEquals(13, between(f.currentOvulation!!, f.upcoming.first().periodStart))
    }

    @Test fun trackRecordIsReportedAndMissesWidenTheMargin() {
        fun width(p: List<Period>) = CyclePredictor.predict(EngineInput(p), p.last().start.plusDays(5))
            .upcoming.first().range80.let { between(it.from, it.to) }
        val regular = periods(29, 29, 29, 29, 29, 29, 29, 29)
        val f = CyclePredictor.predict(EngineInput(regular), regular.last().start.plusDays(5))
        val track = assertNotNull(f.track)
        assertEquals(0.0, track.medianError)
        assertEquals(track.cycles, track.inside)
        assertTrue(width(periods(29, 29, 29, 29, 29, 36, 23, 37)) > width(regular))
    }
}
