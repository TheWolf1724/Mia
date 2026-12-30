package io.github.thewolf1724.mia.ui

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Una regla marcada a mano no pasa de estos días: dos toques que quepan en ellos son su principio y su final. */
private const val RANGE_MAX = 14L

private fun daysBetween(from: LocalDate, to: LocalDate) = ChronoUnit.DAYS.between(from, to)

private fun between(first: LocalDate, last: LocalDate): List<LocalDate> =
    generateSequence(first) { it.plusDays(1) }.takeWhile { !it.isAfter(last) }.toList()

/**
 * Lo que pasa al tocar un día al marcar reglas:
 * - un día marcado se desmarca;
 * - cerca de una regla (antes o después) se rellena todo el tramo hasta él;
 * - suelto, se marca solo ese día: el final lo elige quien lo apunta.
 */
fun togglePeriodDay(days: Set<LocalDate>, day: LocalDate, today: LocalDate): Set<LocalDate> {
    if (day in days) return days - day
    if (day.isAfter(today)) return days

    /** Último día, en la dirección [step], del tramo seguido que incluye [from]. */
    fun edge(from: LocalDate, step: Long): LocalDate {
        var d = from
        while (d.plusDays(step) in days) d = d.plusDays(step)
        return d
    }
    val before = days.filter { it.isBefore(day) }.maxOrNull()
    if (before != null && daysBetween(edge(before, -1), day) < RANGE_MAX)
        return days + between(before.plusDays(1), day)
    val after = days.filter { it.isAfter(day) }.minOrNull()
    if (after != null && daysBetween(day, edge(after, 1)) < RANGE_MAX)
        return days + between(day, after.minusDays(1))
    return days + day
}
