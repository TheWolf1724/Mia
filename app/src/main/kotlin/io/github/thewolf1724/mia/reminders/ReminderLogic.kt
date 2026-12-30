package io.github.thewolf1724.mia.reminders

import io.github.thewolf1724.mia.core.CustomReminder
import io.github.thewolf1724.mia.core.Settings
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** Lógica pura: qué toca avisar y cuándo. */

const val MAX_LATE_DAYS = 14L
private const val HORIZON_DAYS = 400L

data class Snapshot(
    val settings: Settings,
    val periodDays: Set<LocalDate> = emptySet(),
    /** Fecha prevista sin desplazar por el retraso; null si no hay predicción. */
    val expectedPeriod: LocalDate? = null,
    val fertileStarts: Set<LocalDate> = emptySet(),
    val loggedDays: Set<LocalDate> = emptySet(),
    val flowDays: Set<LocalDate> = emptySet(),
    val custom: List<CustomReminder> = emptyList(),
)

sealed interface Alert {
    data object PeriodSoon : Alert
    data object PeriodDue : Alert
    data object PeriodLate : Alert
    data object FlowMissing : Alert
    data object Daily : Alert
    data object Fertile : Alert
    data class Custom(val id: Long, val title: String) : Alert
}

/** «Recordar luego»: dentro de dos horas, pero nunca de madrugada. */
fun laterSlot(now: LocalDateTime): LocalDateTime {
    val at = now.plusHours(2)
    return when {
        at.hour < 8 -> at.toLocalDate().atTime(8, 0)
        at.hour >= 23 -> at.toLocalDate().plusDays(1).atTime(8, 0)
        else -> at
    }
}

private fun timeOf(minutes: Int): LocalTime = LocalTime.ofSecondOfDay(minutes.coerceIn(0, 1439) * 60L)

private fun Settings.periodTimes(): List<LocalTime> =
    periodReminderTimes.ifEmpty { listOf(600) }.map(::timeOf).distinct().sorted()

/** Aviso de regla pendiente (el día previsto o con retraso) vigente en [date], sin mirar la hora. */
fun Snapshot.periodPending(date: LocalDate): Alert? {
    val expected = expectedPeriod ?: return null
    if (!settings.periodReminders || date in periodDays) return null
    if (settings.periodSnoozedUntil?.let { !date.isAfter(it) } == true) return null
    return when (ChronoUnit.DAYS.between(expected, date)) {
        0L -> Alert.PeriodDue
        in 1L..MAX_LATE_DAYS -> Alert.PeriodLate
        else -> null
    }
}

fun Snapshot.flowPending(date: LocalDate): Boolean =
    settings.periodReminders && date !in flowDays &&
        (date in periodDays || (date.minusDays(1) in periodDays && settings.periodEndedOn != date.minusDays(1)))

fun alertsAt(s: Snapshot, at: LocalDateTime): List<Alert> {
    val date = at.toLocalDate()
    val time = at.toLocalTime().truncatedTo(ChronoUnit.MINUTES)
    val cfg = s.settings
    val times = cfg.periodTimes()
    val first = times.first()
    val out = mutableListOf<Alert>()

    if (cfg.periodReminders && cfg.periodEarlyDays > 0 && time == first && !s.flowPending(date) &&
        s.expectedPeriod?.minusDays(cfg.periodEarlyDays.toLong()) == date
    ) out += Alert.PeriodSoon
    when (val p = s.periodPending(date)) {
        Alert.PeriodDue -> if (time in times) out += p
        Alert.PeriodLate -> if (time == first) out += p
        else -> {}
    }
    val flow = s.flowPending(date)
    if (flow && time == times.last()) out += Alert.FlowMissing
    if (cfg.dailyReminder && time == timeOf(cfg.dailyReminderTime) && date !in s.loggedDays && !flow) out += Alert.Daily
    if (cfg.fertileReminder && cfg.showFertile && time == first && date in s.fertileStarts) out += Alert.Fertile
    s.custom.filter { it.enabled && date.dayOfWeek.value in it.daysOfWeek && time == LocalTime.of(it.hour, it.minute) }
        .forEach { out += Alert.Custom(it.id, it.title) }
    return out
}

private fun candidateTimes(s: Snapshot): List<LocalTime> =
    (s.settings.periodTimes() + timeOf(s.settings.dailyReminderTime) +
        s.custom.filter { it.enabled }.map { LocalTime.of(it.hour, it.minute) }).distinct().sorted()

/** Primer instante estrictamente posterior a [after] con algo que avisar. */
fun nextSlot(s: Snapshot, after: LocalDateTime): LocalDateTime? {
    val times = candidateTimes(s)
    for (offset in 0..HORIZON_DAYS) {
        val date = after.toLocalDate().plusDays(offset)
        for (time in times) {
            val at = date.atTime(time)
            if (at.isAfter(after) && alertsAt(s, at).isNotEmpty()) return at
        }
    }
    return null
}

/** Avisos de una alarma programada para [slot] y entregada en [now] (puede llegar tarde). Solo del día actual. */
fun alertsBetween(s: Snapshot, slot: LocalDateTime, now: LocalDateTime): List<Alert> {
    val end = if (now.isBefore(slot)) slot else now
    return candidateTimes(s).map { end.toLocalDate().atTime(it) }
        .filter { !it.isBefore(slot) && !it.isAfter(end) }
        .flatMap { alertsAt(s, it) }
        .distinct()
}
