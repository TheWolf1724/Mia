package io.github.thewolf1724.mia.core

import io.github.thewolf1724.mia.engine.CyclePredictor
import io.github.thewolf1724.mia.engine.DateRange
import io.github.thewolf1724.mia.engine.EngineInput
import io.github.thewolf1724.mia.engine.Forecast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Previsión coherente para la UI y los recordatorios.
 * [expectedPeriod] es la fecha prevista calculada al terminar la última regla: no se desplaza con el retraso,
 * así que «hoy es el día previsto» y «llevas N días de retraso» significan lo mismo en todas partes.
 * En [forecast], el próximo periodo se alinea con esa fecha mientras no haya retraso.
 */
data class Outlook(
    val forecast: Forecast, val expectedPeriod: LocalDate?, val daysLate: Int,
    /** Pasada la fecha prevista pero aún dentro del margen del 80 %: todavía no es un retraso. */
    val withinMargin: Boolean = false,
)

/** Predicción viva: única forma de construir la entrada del motor (la usan la UI y los recordatorios). */
fun MiaRepository.forecast(today: LocalDate = LocalDate.now()): Flow<Forecast> = outlook(today).map { it.forecast }

fun MiaRepository.outlook(today: LocalDate = LocalDate.now()): Flow<Outlook> =
    combine(settings, periods, categories, options, entries(today.minusYears(3), today)) { s, periods, cats, opts, entries ->
        val temperatureId = cats.firstOrNull { it.key == Keys.TEMPERATURE }?.id
        val lhId = opts.firstOrNull { it.key == Keys.LH_POSITIVE }?.id
        fun days(vararg keys: String): Set<LocalDate> {
            val ids = opts.filter { it.key in keys }.map { it.id }.toSet()
            return entries.filter { it.optionId in ids }.map { it.date }.toSet()
        }
        // Temperaturas de días que la alteran (enfermedad, alcohol, mal sueño…): no cuentan.
        // Lo de la noche (alcohol, fiesta) altera la toma de la mañana siguiente.
        val altered = days("other_ill", "other_alcohol", "other_party", "other_travel", "sleep_bad", "sleep_insomnia") +
            days("other_alcohol", "other_party").map { it.plusDays(1) }
        val input = EngineInput(
            periods = periods,
            temperatures = entries.filter { it.categoryId == temperatureId && it.value != null && it.date !in altered }.associate { it.date to it.value!! },
            lhPositive = entries.filter { lhId != null && it.optionId == lhId }.map { it.date }.toSet(),
            mode = s.mode, typicalCycle = s.typicalCycle, typicalPeriod = s.typicalPeriod,
            lutealLength = s.lutealLength, birthYear = s.birthYear, confirmedLong = s.confirmedLong,
            disrupted = days("med_emergency"), forgotten = s.forgottenAdded,
            pauses = s.pauses.map { DateRange(it.first, it.second) },
        )
        buildOutlook(input, today)
    }.distinctUntilChanged().flowOn(Dispatchers.Default) // el cálculo, fuera del hilo de la interfaz

/** Pura (testeable): previsión de hoy + fecha prevista fijada al final de la última regla. */
fun buildOutlook(input: EngineInput, today: LocalDate): Outlook {
    val current = CyclePredictor.predict(input, today)
    val last = input.periods.filter { !it.start.isAfter(today) }.maxByOrNull { it.start }
        ?: return Outlook(current.copy(daysLate = 0), null, 0)
    val baseDay = minOf(last.end, today)
    val base = CyclePredictor.predict(input, baseDay).upcoming.firstOrNull()?.takeIf { current.upcoming.isNotEmpty() }
    val measured = current.confirmedNext
    val expected = base?.periodStart?.let { measured?.date ?: it }
        ?: return Outlook(current.copy(daysLate = 0), null, 0)
    val late = ChronoUnit.DAYS.between(expected, today).toInt().coerceAtLeast(0)
    val aligned = if (late == 0 && current.upcoming.isNotEmpty()) {
        val next = current.upcoming.first()
        val length = ChronoUnit.DAYS.between(next.periodStart, next.periodEnd)
        val shift = ChronoUnit.DAYS.between(next.periodStart, expected)
        val fixed = next.copy(
            periodStart = expected,
            ovulation = next.ovulation?.plusDays(shift),
            fertile = next.fertile?.let { DateRange(it.from.plusDays(shift), it.to.plusDays(shift)) },
            periodEnd = expected.plusDays(length),
            range80 = DateRange(minOf(next.range80.from, expected), maxOf(next.range80.to, expected)),
            range95 = DateRange(minOf(next.range95.from, expected), maxOf(next.range95.to, expected)),
        )
        current.copy(upcoming = listOf(fixed) + current.upcoming.drop(1), daysLate = 0)
    } else current.copy(daysLate = late)
    return Outlook(aligned, expected, late, withinMargin = late > 0 && !today.isAfter(measured?.marginEnd ?: base.range80.to))
}
