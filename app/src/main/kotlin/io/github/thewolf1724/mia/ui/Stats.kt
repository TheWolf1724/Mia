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

/** Lo que de verdad se ha registrado, sin estimaciones ni valores de referencia. */
data class Observed(val cycle: Double?, val cycles: Int, val period: Double?, val periods: Int, val difference: Double?)

fun observed(rows: List<CycleRow>, today: LocalDate): Observed {
    val lengths = rows.mapNotNull { it.length }.filter { it in 15..90 }.takeLast(12)
    val durations = rows.filter { it.start.plusDays(it.periodDays - 1L) < today }.map { it.periodDays }.filter { it in 2..15 }.takeLast(12) // como el motor: un solo día suele ser sin terminar de anotar
    // Solo entre ciclos que de verdad fueron seguidos.
    val changes = rows.map { r -> r.length?.takeIf { it in 15..90 } }
        .zipWithNext { a, b -> if (a != null && b != null) kotlin.math.abs(b - a) else null }.filterNotNull().takeLast(11).sorted()
    fun mean(x: List<Int>) = x.takeIf { it.isNotEmpty() }?.average()?.let { Math.round(it * 10) / 10.0 }
    // Mediana de la diferencia entre ciclos seguidos: medida de variabilidad de Li 2020.
    val difference = changes.takeIf { it.isNotEmpty() }?.let { (it[(it.size - 1) / 2] + it[it.size / 2]) / 2.0 }
    return Observed(mean(lengths), lengths.size, mean(durations), durations.size, difference)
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
        date <= ovulation -> Phase.FERTILE // seis días que acaban en la ovulación (Wilcox 1995)
        else -> Phase.LUTEAL
    }
}

/** Opciones más marcadas en cada fase (síntomas, ánimo y categorías propias). */
fun symptomsByPhase(
    entries: List<Entry>, periods: List<Period>, categories: List<Category>, options: List<Option>, luteal: Int,
): Map<Phase, List<Pair<Option, Int>>> {
    val wanted = categories.filter { it.kind == Kind.CHIPS && (it.key == Keys.SYMPTOMS || it.key == Keys.MOOD || !it.builtin) }
        .map { it.id }.toSet()
    val lengths = cycleRows(periods).mapNotNull { it.length }.filter { it in 15..90 }
    val average = if (lengths.isEmpty()) 29 else lengths.average().toInt()
    val byId = options.associateBy { it.id }
    return entries.filter { it.categoryId in wanted && it.optionId in byId }
        .mapNotNull { e -> phaseOf(e.date, periods, average, luteal)?.let { it to byId.getValue(e.optionId!!) } }
        .groupBy({ it.first }, { it.second })
        .mapValues { (_, list) -> list.groupingBy { it }.eachCount().toList().sortedByDescending { it.second }.take(5) }
}

/**
 * Opciones para el registro rápido: primero las que más has marcado en [history] (sin contar la regla, que tiene
 * su propio botón) y, si faltan, las primeras de Síntomas y Ánimo. Solo opciones y categorías visibles.
 */
fun quickOptions(history: List<Entry>, categories: List<Category>, options: List<Option>, limit: Int): List<Pair<Category, Option>> {
    val visible = categories.filter { !it.hidden && it.kind == Kind.CHIPS && it.key != Keys.FLOW }.associateBy { it.id }
    val usable = options.filter { !it.hidden && it.categoryId in visible }.associateBy { it.id }
    val frequent = history.mapNotNull { it.optionId }.filter { it in usable }
        .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { usable.getValue(it.key) }
    val defaults = listOf(Keys.SYMPTOMS, Keys.MOOD).flatMap { key ->
        val c = visible.values.firstOrNull { it.key == key } ?: return@flatMap emptyList()
        usable.values.filter { it.categoryId == c.id }.take(limit / 2)
    }
    return (frequent + defaults).distinctBy { it.id }.take(limit).map { visible.getValue(it.categoryId) to it }
}

/** Los accesos rápidos, cada apartado por separado y en el orden del registro. */
fun byCategory(quick: List<Pair<Category, Option>>): List<Pair<Category, List<Option>>> =
    quick.groupBy({ it.first }, { it.second }).toList().sortedBy { it.first.position }
