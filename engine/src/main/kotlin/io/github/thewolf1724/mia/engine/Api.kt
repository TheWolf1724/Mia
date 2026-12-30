package io.github.thewolf1724.mia.engine

import java.time.LocalDate

/** API pública del motor (contrato fijo; la implementación va en CyclePredictor). */
enum class Mode { CYCLE, TRYING, PREGNANCY, POSTPARTUM, PERIMENOPAUSE, HORMONAL_CONTRACEPTION }

data class Period(val start: LocalDate, val end: LocalDate)

data class EngineInput(
    val periods: List<Period>,
    val temperatures: Map<LocalDate, Double> = emptyMap(),
    val lhPositive: Set<LocalDate> = emptySet(),
    val mode: Mode = Mode.CYCLE,
    val typicalCycle: Int? = null,
    val typicalPeriod: Int? = null,
    val lutealLength: Int? = null,
    val birthYear: Int? = null,
    /** Inicios de ciclos largos que la persona confirma que fueron así. */
    val confirmedLong: Set<LocalDate> = emptySet(),
    /** Días que pueden alterar su ciclo (anticoncepción de urgencia): pesa menos en el aprendizaje. */
    val disrupted: Set<LocalDate> = emptySet(),
    /** Embarazo, posparto o anticoncepción hormonal: esos ciclos no se aprenden. */
    val pauses: List<DateRange> = emptyList(),
    /** Veces que la persona añadió una regla que había olvidado. */
    val forgotten: Int = 0,
)

/** Ciclo demasiado largo que quizá oculta una regla sin registrar. */
data class Forgotten(val start: LocalDate, val length: Int, val proposed: LocalDate, val periodDays: Int)

data class DateRange(val from: LocalDate, val to: LocalDate) {
    operator fun contains(d: LocalDate) = !d.isBefore(from) && !d.isAfter(to)
}

data class PredictedCycle(
    val periodStart: LocalDate,
    val periodEnd: LocalDate,
    val range80: DateRange,
    val range95: DateRange,
    val ovulation: LocalDate?,
    val fertile: DateRange?,
)

data class Forecast(
    /** Primer elemento = próximo periodo. Vacío si el modo no permite predecir. */
    val upcoming: List<PredictedCycle>,
    /** Ventana fértil y ovulación del ciclo EN CURSO. */
    val currentOvulation: LocalDate?,
    val currentFertile: DateRange?,
    val cycleDay: Int?,
    val averageCycle: Double?,
    val averagePeriod: Double?,
    val variability: Double?,
    val cyclesUsed: Int,
    /** Días de retraso respecto a la fecha prevista (0 si no hay). */
    val daysLate: Int,
    val explanation: String,
    /** Avisos informativos en español (nunca diagnósticos). */
    val notices: List<String>,
    val forgotten: Forgotten? = null,
    /** Próxima regla contada desde una ovulación medida (LH o temperatura) en el ciclo en curso. */
    val confirmedNext: ConfirmedNext? = null,
    /** Fase lútea usada (aprendida de la persona cuando hay mediciones). */
    val lutealDays: Int? = null,
    /** Cómo se han cumplido las previsiones anteriores de esta persona. */
    val track: TrackRecord? = null,
)

data class ConfirmedNext(val date: LocalDate, val marginEnd: LocalDate)

/** [cycles] previsiones rehechas; [medianError] en días; [inside] cuántas cayeron dentro del margen. */
data class TrackRecord(val cycles: Int, val medianError: Double, val inside: Int)
