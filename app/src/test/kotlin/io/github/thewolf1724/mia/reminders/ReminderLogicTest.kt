package io.github.thewolf1724.mia.reminders

import io.github.thewolf1724.mia.core.CustomReminder
import io.github.thewolf1724.mia.core.Settings
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReminderLogicTest {
    // Datos ficticios. 2030-03-11 es lunes.
    private val day = LocalDate.of(2030, 3, 11)
    private val base = Snapshot(Settings(), expectedPeriod = day)
    private fun at(d: LocalDate, h: Int, m: Int = 0) = d.atTime(h, m)

    @Test fun earlyNoticeAtFirstHour() {
        assertEquals(at(day.minusDays(2), 10), nextSlot(base, at(day.minusDays(10), 12)))
        assertEquals(listOf<Alert>(Alert.PeriodSoon), alertsAt(base, at(day.minusDays(2), 10)))
    }

    @Test fun dueDayInsistsAtEveryTime() {
        for (h in listOf(10, 16, 21)) assertEquals(listOf<Alert>(Alert.PeriodDue), alertsAt(base, at(day, h)))
        assertEquals(at(day, 16), nextSlot(base, at(day, 10)))
    }

    @Test fun markedOrSnoozedStopsInsisting() {
        assertNull(base.copy(periodDays = setOf(day)).periodPending(day))
        val snoozed = base.copy(settings = Settings(periodSnoozedUntil = day))
        assertEquals(emptyList(), alertsAt(snoozed, at(day, 16)))
        assertEquals(at(day.plusDays(1), 10), nextSlot(snoozed, at(day, 10)))
    }

    @Test fun lateOnceADayUpToLimit() {
        assertEquals(listOf<Alert>(Alert.PeriodLate), alertsAt(base, at(day.plusDays(1), 10)))
        assertEquals(emptyList(), alertsAt(base, at(day.plusDays(1), 16)))
        assertEquals(Alert.PeriodLate, base.periodPending(day.plusDays(MAX_LATE_DAYS)))
        assertNull(nextSlot(base, at(day.plusDays(MAX_LATE_DAYS), 10)))
    }

    @Test fun flowAskedWhilePeriodRunsAndMissing() {
        val s = Snapshot(Settings(dailyReminder = true, dailyReminderTime = 1260), periodDays = setOf(day))
        assertEquals(listOf<Alert>(Alert.FlowMissing), alertsAt(s, at(day, 21)))
        assertEquals(emptyList(), alertsAt(s.copy(flowDays = setOf(day), loggedDays = setOf(day)), at(day, 21)))
    }

    @Test fun dailyOnlyWithoutEntry() {
        val s = Snapshot(Settings(dailyReminder = true))
        assertEquals(at(day, 21, 30), nextSlot(s, at(day, 8)))
        assertEquals(at(day.plusDays(1), 21, 30), nextSlot(s.copy(loggedDays = setOf(day)), at(day, 8)))
    }

    @Test fun fertileOnlyIfShownAndEnabled() {
        val s = Snapshot(Settings(fertileReminder = true), fertileStarts = setOf(day))
        assertEquals(listOf<Alert>(Alert.Fertile), alertsAt(s, at(day, 10)))
        assertNull(nextSlot(s.copy(settings = Settings(fertileReminder = true, showFertile = false)), at(day, 8)))
    }

    @Test fun customRespectsWeekdaysAndEnabled() {
        val r = CustomReminder(1, "Prueba", 9, 15, setOf(3))
        val s = Snapshot(Settings(), custom = listOf(r))
        assertEquals(at(day.plusDays(2), 9, 15), nextSlot(s, at(day, 8)))
        assertNull(nextSlot(s.copy(custom = listOf(r.copy(enabled = false))), at(day, 8)))
    }

    @Test fun lateDeliveryCollapsesMissedSlotsOfToday() {
        assertEquals(listOf<Alert>(Alert.PeriodDue), alertsBetween(base, at(day, 10), at(day, 17)))
        assertEquals(emptyList(), alertsBetween(base, at(day.minusDays(2), 10), at(day.minusDays(1), 9)))
    }

    @Test fun disabledPeriodReminders() {
        assertNull(nextSlot(base.copy(settings = Settings(periodReminders = false)), at(day.minusDays(5), 8)))
    }
}
