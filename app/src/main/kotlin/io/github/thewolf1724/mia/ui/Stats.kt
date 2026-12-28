package io.github.thewolf1724.mia.ui

import io.github.thewolf1724.mia.core.*
import io.github.thewolf1724.mia.engine.Period
import java.time.LocalDate
import java.time.temporal.ChronoUnit

data class CycleRow(val start: LocalDate, val periodDays: Int, val length: Int?)

fun cycleRows(periods: List<Period>): List<CycleRow> = periods.mapIndexed { i, p ->
    CycleRow(
        p.start,
        ChronoUnit.DAYS.between(p.start, p.end).toInt() + 1,
        periods.getOrNull(i + 1)?.let { ChronoUnit.DAYS.between(p.start, it.start).toInt() },
    )
}

enum class Phase(val label: String) { PERIOD("Regla"), FOLLICULAR("Folicular"), FERTILE("Fértil (estimada)"), LUTEAL("Lútea (estimada)") }

/** Fase aproximada de una fecha, contando la ovulación hacia atrás desde la siguiente regla. */
private fun phaseOf(date: LocalDate, periods: List<Period>, averageCycle: Int, luteal: Int): Phase? {
    val i = periods.indexOfLast { it.start <= date }
    if (i < 0) return null
    val p = periods[i]
    if (date <= p.end) return Phase.PERIOD
    val next = periods.getOrNull(i + 1)?.start ?: p.start.plusDays(averageCycle.toLong())
    // Ciclos demasiado largos o fechas pasadas la regla esperada no se pueden situar.
    if (date >= next || ChronoUnit.DAYS.between(p.start, next) > 90) return null
    val ovulation = next.minusDays(luteal.toLong())
    return when {
        date < ovulation.minusDays(5) -> Phase.FOLLICULAR
        date <= ovulation.plusDays(1) -> Phase.FERTILE
        else -> Phase.LUTEAL
    }
}

/** Opciones más marcadas en cada fase (síntomas, ánimo y categorías propias). */
fun symptomsByPhase(
    entries: List<Entry>, periods: List<Period>, categories: List<Category>, options: List<Option>, luteal: Int,
): Map<Phase, List<Pair<String, Int>>> {
    val wanted = categories.filter { it.kind == Kind.CHIPS && (it.key == Keys.SYMPTOMS || it.key == Keys.MOOD || !it.builtin) }
        .map { it.id }.toSet()
    val lengths = cycleRows(periods).mapNotNull { it.length }.filter { it in 15..90 }
    val average = if (lengths.isEmpty()) 28 else lengths.average().toInt()
    val names = options.associate { it.id to "${it.emoji} ${it.name}" }
    return entries.filter { it.categoryId in wanted && it.optionId in names }
        .mapNotNull { e -> phaseOf(e.date, periods, average, luteal)?.let { it to names.getValue(e.optionId!!) } }
        .groupBy({ it.first }, { it.second })
        .mapValues { (_, list) -> list.groupingBy { it }.eachCount().toList().sortedByDescending { it.second }.take(5) }
}
