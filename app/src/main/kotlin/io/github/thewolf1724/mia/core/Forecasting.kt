package io.github.thewolf1724.mia.core

import io.github.thewolf1724.mia.engine.CyclePredictor
import io.github.thewolf1724.mia.engine.EngineInput
import io.github.thewolf1724.mia.engine.Forecast
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate

/** Predicción viva: única forma de construir la entrada del motor (la usan la UI y los recordatorios). */
fun MiaRepository.forecast(today: LocalDate = LocalDate.now()): Flow<Forecast> =
    combine(settings, periods, categories, options, entries(today.minusYears(3), today)) { s, periods, cats, opts, entries ->
        val temperatureId = cats.firstOrNull { it.key == Keys.TEMPERATURE }?.id
        val lhId = opts.firstOrNull { it.key == Keys.LH_POSITIVE }?.id
        CyclePredictor.predict(
            EngineInput(
                periods = periods,
                temperatures = entries.filter { it.categoryId == temperatureId && it.value != null }.associate { it.date to it.value!! },
                lhPositive = entries.filter { lhId != null && it.optionId == lhId }.map { it.date }.toSet(),
                mode = s.mode, typicalCycle = s.typicalCycle, typicalPeriod = s.typicalPeriod,
                lutealLength = s.lutealLength, birthYear = s.birthYear,
            ),
            today,
        )
    }
