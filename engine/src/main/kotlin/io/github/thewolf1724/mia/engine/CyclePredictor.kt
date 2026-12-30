package io.github.thewolf1724.mia.engine

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Motor de predicción de MIA (docs/arquitectura/algoritmo-prediccion.md, v0.1).
 * Función pura: sin E/S, sin red, sin aleatoriedad. Todas las fechas son estimaciones estadísticas.
 */
object CyclePredictor {
    /** Número de ciclos futuros que se devuelven en [Forecast.upcoming]. */
    const val HORIZON = 13
    private const val TARGET_MISS = 0.2
    private const val ADAPT = 0.02
    private const val REPLAY = 24

    internal const val DISCLAIMER =
        "La ventana fértil es una estimación estadística. No uses MIA para evitar o buscar un embarazo sin consejo profesional."

    private val ES = Locale.forLanguageTag("es-ES")
    private val DAY = DateTimeFormatter.ofPattern("d 'de' MMMM", ES)

    /**
     * Ancho del margen ajustado a cada persona: se rehacen en orden las previsiones pasadas y, tras cada fallo, el
     * margen se abre un poco (y se cierra tras cada acierto). Inferencia conforme adaptativa, Gibbs y Candès 2021.
     */
    fun predict(input: EngineInput, today: LocalDate): Forecast {
        val starts = sanitize(input.periods, today, mutableListOf())
        var alpha = TARGET_MISS
        val errors = ArrayList<Int>()
        var inside = 0
        val lengths = starts.zipWithNext { a, b -> days(a.start, b.start) }
        val labels = labelled(input, starts.map { it.start }, lengths, priorFor(input, today), halfLifeFor(input.mode)).labels
        for (i in maxOf(2, starts.size - REPLAY) until starts.size) {
            val previous = starts[i - 1]
            val actual = starts[i].start
            // Un hueco o un olvido no dicen nada sobre el margen.
            if (labels[i - 1].q <= 0 || days(previous.start, actual) > 90) continue
            val asOf = minOf(previous.end, actual.minusDays(1))
            val past = input.copy(
                periods = starts.subList(0, i),
                temperatures = input.temperatures.filterKeys { !it.isAfter(asOf) },
                lhPositive = input.lhPositive.filterTo(HashSet()) { !it.isAfter(asOf) },
            )
            val next = forecast(past, asOf, alpha, 1).upcoming.firstOrNull() ?: continue
            errors += abs(days(next.periodStart, actual))
            val hit = actual in next.range80
            if (hit) inside++
            alpha = (alpha + ADAPT * (TARGET_MISS - if (hit) 0.0 else 1.0)).coerceIn(0.05, 0.30)
        }
        val track = errors.sorted().takeIf { it.size >= 3 }
            ?.let { TrackRecord(it.size, (it[(it.size - 1) / 2] + it[it.size / 2]) / 2.0, inside) }
        val result = forecast(input, today, alpha, HORIZON)
        if (track == null) return result
        return result.copy(
            track = track,
            explanation = result.explanation + " En tus últimos ${track.cycles} ciclos, MIA habría acertado la regla con " +
                "${fmt(track.medianError)} días de desviación (mediana).",
        )
    }

    private fun ageOf(input: EngineInput, today: LocalDate) = input.birthYear?.let { today.year - it }?.takeIf { it in 8..70 }

    private fun halfLifeFor(mode: Mode) = if (mode == Mode.PERIMENOPAUSE || mode == Mode.POSTPARTUM) 6.0 else 12.0

    private fun priorFor(input: EngineInput, today: LocalDate): Nig {
        val age = ageOf(input, today)
        val teen = age != null && age < 16
        return LengthModel.prior(
            mu0 = input.typicalCycle?.coerceIn(18, 90)?.toDouble()
                ?: when { teen -> 30.0; age != null && age >= 40 -> 28.0; else -> 29.0 },
            kappa0 = if (input.typicalCycle != null) 1.0 else 0.6,
            alpha0 = if (input.mode == Mode.PERIMENOPAUSE || teen) 2.0 else 3.0,
        )
    }

    /** Etiquetado de cada ciclo, con lo que la persona sabe de él. */
    private fun labelled(input: EngineInput, starts: List<LocalDate>, lengths: List<Int>, prior: Nig, halfLife: Double): Labeling {
        val confirmed = lengths.indices.filter { starts[it] in input.confirmedLong }.toSet()
        val labeling = LengthModel.label(
            lengths, prior, halfLife, confirmed, LengthModel.forgetting(input.forgotten, input.confirmedLong.size),
            // Ciclos que pisan un embarazo, posparto o anticoncepción: ni se aprenden ni se pregunta por ellos.
            lengths.indices.filter { i ->
                val from = starts[i]
                val to = from.plusDays(lengths[i] - 1L)
                input.pauses.any { !it.from.isAfter(to) && it.to.isAfter(from) }
            }.toSet(),
        )
        val labels = labeling.labels.mapIndexed { i, label ->
            val from = starts[i]
            val to = from.plusDays(lengths[i] - 1L)
            when {
                label == Quality.VALID && input.disrupted.any { it in DateRange(from, to) } -> Quality.ATYPICAL
                else -> label
            }
        }
        return labeling.copy(labels = labels)
    }

    private fun forecast(input: EngineInput, today: LocalDate, alpha: Double, horizon: Int): Forecast {
        val notices = mutableListOf<String>()
        val periods = sanitize(input.periods, today, notices)
        val starts = periods.map { it.start }
        val age = input.birthYear?.let { today.year - it }?.takeIf { it in 8..70 }
        val mode = input.mode
        val peri = mode == Mode.PERIMENOPAUSE
        val teen = age != null && age < 16

        // ---- Longitud de ciclo (§4, §5) ----
        val prior = priorFor(input, today)
        val baseH = halfLifeFor(mode)
        val lengths = starts.zipWithNext { a, b -> days(a, b) }
        val labeling = labelled(input, starts, lengths, prior, baseH)
        val post = LengthModel.fit(lengths, labeling.labels, labeling.prior, labeling.halfLife)
        val used = labeling.labels.count { it.q > 0 }
        val atypical = labeling.labels.count { it == Quality.ATYPICAL }
        val missed = labeling.labels.count { it == Quality.MISSED }
        val excluded = labeling.labels.count { it == Quality.EXCLUDED }

        // ---- Duración del sangrado (§4.6) ----
        val closed = periods.filter { it.end.isBefore(today) }
        val durations = closed.map { days(it.start, it.end) + 1 }.filter { it in 2..15 }
        val durPost = posterior(
            Nig(input.typicalPeriod?.coerceIn(1, 12)?.toDouble() ?: 4.0, 1.0, 3.0, 4.0),
            durations.map { it.toDouble() },
            durations.indices.map { recencyWeight(durations.size - 1 - it, 12.0) },
        )
        val periodLen = durPost.mu.roundToInt().coerceIn(1, 12)

        // ---- Fase lútea (§7) ----
        val luteal = mutableListOf<Double>()
        for (j in 0 until starts.size - 1) {
            val ov = Ovulation.detect(starts[j], starts[j + 1], input.temperatures, input.lhPositive) ?: continue
            val f = days(ov.first, starts[j + 1])
            if (f in 7..20) luteal += f.toDouble()
        }
        val lutPost = posterior(
            Nig(input.lutealLength?.coerceIn(8, 18)?.toDouble() ?: 13.4, 1.0, 3.0, 8.0),
            luteal, luteal.indices.map { recencyWeight(luteal.size - 1 - it, 12.0) },
        )
        val lutealDays = lutPost.mu.roundToInt()
        if (luteal.size >= 2 && luteal.takeLast(3).count { it < 10 } >= 2)
            notices += "Tus últimas fases lúteas registradas parecen cortas (menos de 10 días). Es solo informativo; consulta a un profesional si te preocupa."

        val averageCycle = if (used > 0) post.mu else input.typicalCycle?.toDouble()
        val averagePeriod = if (durations.isNotEmpty()) durPost.mu else input.typicalPeriod?.toDouble()
        val variability = if (used >= 2) sqrt(post.sigma2) else null

        healthNotices(lengths, labeling, periods, today, age, mode, notices)

        // ---- Modos en pausa (§6) ----
        val lastStart = starts.lastOrNull()
        if (lastStart != null && input.disrupted.any { !it.isBefore(lastStart) && !it.isAfter(today) })
            notices += "Has apuntado anticoncepción de urgencia en este ciclo: la próxima regla puede adelantarse o retrasarse (Raymond 2006)."
        val paused = when (mode) {
            Mode.PREGNANCY -> {
                notices += "Predicciones en pausa durante el embarazo."
                if (lastStart != null) {
                    val d = days(lastStart, today)
                    if (d in 0..300) notices += "Semana ${d / 7} de embarazo contando desde la última regla " +
                        "(fecha probable de parto: ${lastStart.plusDays(280).format(DAY)}; la ecografía manda)."
                }
                true
            }
            Mode.POSTPARTUM -> {
                notices += "Tu ciclo se está reajustando tras el parto: no se predice la primera regla y las estimaciones serán poco precisas durante unos meses. La ovulación puede ocurrir antes de la primera regla."
                true
            }
            Mode.HORMONAL_CONTRACEPTION -> {
                notices += "Con anticoncepción hormonal MIA no calcula ovulación ni ventana fértil: el método puede alterar el sangrado y la ovulación."
                true
            }
            else -> false
        }
        if (paused || lastStart == null) {
            if (lastStart == null && !paused) notices += "Registra tu primera regla para empezar a ver predicciones."
            val expl = "Modelo bayesiano local, versión $ALGO_VERSION. " +
                if (paused) "Predicciones de regla y fertilidad en pausa por el modo actual." else "Aún no hay reglas registradas."
            return Forecast(emptyList(), null, null, null, averageCycle, averagePeriod, variability, used, 0, expl, notices)
        }

        // ---- Próximo inicio, ciclo en curso y retraso (§4.4) ----
        val d = days(lastStart, today)
        val t = post.predictive()
        val stale = d > maxOf(90.0, t.quantile(0.975))
        if (stale) notices += "Hace mucho que no registras una regla: la ventana fértil está en pausa hasta que te pongas al día."
        val calendarOvulation = (mode == Mode.CYCLE || mode == Mode.TRYING) && !stale
        val detected = Ovulation.detect(lastStart, today.plusDays(1), input.temperatures, input.lhPositive)
        // Pasada la fecha en que tocaba la regla, un positivo o una temperatura alta también pueden ser embarazo
        // (el test de ovulación reacciona con la hCG): no se mueve la fecha ni se callan los avisos.
        val doubtful = detected != null && !peri && days(lastStart, detected.first) > post.mu.roundToInt()
        if (doubtful) notices += "Hay señales de ovulación posteriores a la fecha en que esperabas la regla. Puede ser una ovulación tardía o un embarazo: valora hacer un test de embarazo."
        val currentConfirmed = detected.takeUnless { doubtful }
        // Con la ovulación medida, la próxima regla se cuenta desde ella con la fase lútea personal, que varía
        // menos que la folicular (Bull 2019). Antes del día 8 no se usa (decisión de diseño).
        val measured = currentConfirmed?.takeIf { calendarOvulation || peri }?.first
            ?.let { days(lastStart, it) }?.takeIf { it >= 8 }
        val base = measured?.toDouble() ?: 0.0
        val dist = if (measured != null) lutPost.predictive() else t
        fun q(p: Double) = base + dist.quantile(p)
        val expectedOffset = (if (measured != null) base + lutPost.mu else post.mu).roundToInt().coerceAtLeast(15)
        val daysLate = (d - expectedOffset).coerceAtLeast(0)
        val truncated = d - base > dist.quantile(0.10)
        fun cond(p: Double) = if (truncated) base + dist.truncatedQuantile(d - base, p) else q(p)
        val center = when {
            truncated -> cond(0.5)
            measured != null -> base + lutPost.mu
            else -> post.mu
        }
        // El ajuste se calibra sin ovulación medida: con ella no se aplica.
        val miss = if (measured != null) TARGET_MISS else alpha
        val tail95 = minOf(0.025, miss / 4)
        val lo80 = cond(miss / 2); val hi80 = cond(1 - miss / 2)
        val lo95 = cond(tail95); val hi95 = cond(1 - tail95)
        if (truncated && d > q(0.975))
            notices += "Tu regla lleva $daysLate días de retraso respecto a tu patrón habitual. Puede deberse a muchos motivos (estrés, embarazo, cambios de peso o de ejercicio…); consulta a un profesional si te preocupa."
        val firstOffset = maxOf(center.roundToInt(), d + 1)

        // Inicios de los ciclos futuros (k = 0 es el próximo). Uno más que HORIZON para calcular la última ovulación.
        val step = post.mu.coerceAtLeast(15.0)
        val offsets = ArrayList<Int>()
        val ranges80 = ArrayList<Pair<Int, Int>>(); val ranges95 = ArrayList<Pair<Int, Int>>()
        for (k in 0..horizon) {
            val pointOff: Int; var r80: Pair<Double, Double>; var r95: Pair<Double, Double>
            if (k == 0) {
                pointOff = firstOffset; r80 = lo80 to hi80; r95 = lo95 to hi95
            } else {
                pointOff = (center + k * step).roundToInt().coerceAtLeast(offsets.last() + 15)
                if (!truncated && measured == null) {
                    val s = post.sumPredictive(k + 1)
                    r80 = s.quantile(0.10) to s.quantile(0.90); r95 = s.quantile(0.025) to s.quantile(0.975)
                } else {
                    // Suma de la t truncada del próximo y k ciclos completos: semianchuras en cuadratura.
                    val s = post.sumPredictive(k)
                    val c = center + k * step
                    fun hw(a: Double, q: Double) = sqrt(a * a + (s.quantile(q) - s.loc).let { it * it })
                    r80 = (c - hw(center - lo80, 0.90)) to (c + hw(hi80 - center, 0.90))
                    r95 = (c - hw(center - lo95, 0.975)) to (c + hw(hi95 - center, 0.975))
                }
            }
            offsets += pointOff
            val a80 = minOf(floor(r80.first).toInt(), pointOff); val b80 = maxOf(ceil(r80.second).toInt(), pointOff)
            val a95 = minOf(floor(r95.first).toInt(), a80); val b95 = maxOf(ceil(r95.second).toInt(), b80)
            ranges80 += a80 to b80; ranges95 += a95 to b95
        }

        // ---- Ovulación y ventana fértil (§7) ----
        val upcoming = (0 until horizon).map { k ->
            val start = lastStart.plusDays(offsets[k].toLong())
            val ov = if (calendarOvulation) lastStart.plusDays((offsets[k + 1] - lutealDays).toLong()) else null
            val fertile = ov?.let { o -> DateRange(maxOf(o.minusDays(5), start.plusDays(1)), o) }?.takeIf { !it.to.isBefore(it.from) }
            PredictedCycle(
                periodStart = start,
                periodEnd = start.plusDays(periodLen - 1L),
                range80 = DateRange(lastStart.plusDays(ranges80[k].first.toLong()), lastStart.plusDays(ranges80[k].second.toLong())),
                range95 = DateRange(lastStart.plusDays(ranges95[k].first.toLong()), lastStart.plusDays(ranges95[k].second.toLong())),
                ovulation = if (fertile != null) ov else null,
                fertile = fertile,
            )
        }
        val currentOv: LocalDate?
        val ovSource: OvulationSource?
        when {
            currentConfirmed != null && (calendarOvulation || peri) -> { currentOv = currentConfirmed.first; ovSource = currentConfirmed.second }
            calendarOvulation -> {
                // Una ovulación estimada que ya pasó no se va moviendo con el retraso.
                val offset = if (expectedOffset - lutealDays <= d) expectedOffset else firstOffset
                currentOv = lastStart.plusDays((offset - lutealDays).toLong()); ovSource = OvulationSource.CALENDAR
            }
            else -> { currentOv = null; ovSource = null }
        }
        val currentFertile = currentOv?.let { o -> DateRange(maxOf(o.minusDays(5), lastStart), o) }
            ?.takeIf { !it.to.isBefore(it.from) && it.from.isAfter(lastStart.minusDays(1)) }
        val currentOvOut = if (currentFertile != null) currentOv else null
        if (peri && currentOvOut == null)
            notices += "En la perimenopausia la ovulación no se estima por calendario; solo se muestra si la confirman la temperatura o los test de LH."
        if (currentFertile != null || upcoming.any { it.fertile != null }) notices += DISCLAIMER

        // ---- Explicación ----
        val sb = StringBuilder()
        if (used == 0) sb.append("Aún no hay ciclos completos: la estimación usa valores de referencia")
            .append(if (input.typicalCycle != null) " y la duración habitual que indicaste (${input.typicalCycle} días). " else " (ciclo medio de ${fmt(prior.mu)} días). ")
        else {
            sb.append("Basado en $used ciclo${if (used == 1) "" else "s"}")
            val extra = listOfNotNull(
                if (missed > 0) "$missed sin usar por posible olvido de registro" else null,
                if (atypical > 0) "$atypical atípico${if (atypical == 1) "" else "s"} con menos peso" else null,
                if (excluded > 0) "$excluded ciclo${if (excluded == 1) "" else "s"} en pausa sin usar" else null,
            )
            if (extra.isNotEmpty()) sb.append(" (").append(extra.joinToString("; ")).append(")")
            sb.append(": duración media ponderada ${fmt(post.mu)} días, variabilidad ±${fmt(sqrt(post.sigma2))} días. ")
            if (used < 3) sb.append("Con pocos ciclos la estimación se apoya sobre todo en valores de referencia; mejorará con cada regla que registres. ")
            if (labeling.patternChangeAt >= 0 && lengths.size - 1 - labeling.patternChangeAt < 6)
                sb.append("Se ha detectado un cambio de patrón y se da más peso a los ciclos recientes. ")
        }
        sb.append("Margen más probable: ${lastStart.plusDays(ranges80[0].first.toLong()).format(DAY)} – ${lastStart.plusDays(ranges80[0].second.toLong()).format(DAY)}. ")
        when (ovSource) {
            OvulationSource.CALENDAR -> sb.append("Ovulación estimada por calendario (fase lútea de ${lutealDays} días")
                .append(if (luteal.isNotEmpty()) ", ajustada con ${luteal.size} ciclo${if (luteal.size == 1) "" else "s"} con temperatura o LH)." else ").")
            OvulationSource.TEMPERATURE -> sb.append("Ovulación del ciclo actual confirmada por temperatura basal (a posteriori).")
            OvulationSource.LH -> sb.append("Ovulación del ciclo actual estimada a partir del test de LH positivo.")
            OvulationSource.LH_TEMPERATURE -> sb.append("Ovulación del ciclo actual estimada con test de LH y confirmada por temperatura.")
            null -> sb.append("Sin estimación de ovulación en el modo actual.")
        }
        sb.append(" Modelo bayesiano local, versión $ALGO_VERSION.")

        return Forecast(
            upcoming = upcoming,
            currentOvulation = currentOvOut,
            currentFertile = currentFertile,
            cycleDay = d + 1,
            averageCycle = averageCycle,
            averagePeriod = averagePeriod,
            variability = variability,
            cyclesUsed = used,
            daysLate = daysLate,
            explanation = sb.toString().trim(),
            notices = notices.distinct(),
            lutealDays = lutealDays,
            confirmedNext = measured?.let {
                ConfirmedNext(lastStart.plusDays(expectedOffset.toLong()), lastStart.plusDays(ceil(q(1 - miss / 2)).toLong()))
            },
            forgotten = (maxOf(0, lengths.size - 3) until lengths.size).lastOrNull { it in labeling.missedK }?.let { j ->
                val proposed = starts[j].plusDays(Math.round(lengths[j].toDouble() / labeling.missedK.getValue(j)))
                Forgotten(starts[j], lengths[j], proposed, periodLen)
            },
        )
    }

    /** Quita fechas futuras, ordena, corrige finales imposibles y fusiona inicios a menos de 10 días. */
    internal fun sanitize(raw: List<Period>, today: LocalDate, notices: MutableList<String>): List<Period> {
        val future = raw.count { it.start.isAfter(today) }
        if (future > 0) notices += "Se han ignorado $future registro${if (future == 1) "" else "s"} de regla con fecha futura."
        val sorted = raw.filter { !it.start.isAfter(today) }
            .map { if (it.end.isBefore(it.start)) Period(it.start, it.start) else it }
            .map { if (days(it.start, it.end) > 20) Period(it.start, it.start.plusDays(20)) else it }
            .sortedBy { it.start }
        val out = ArrayList<Period>()
        var merged = 0
        for (p in sorted) {
            val last = out.lastOrNull()
            if (last != null && (days(last.start, p.start) < 10 || !p.start.isAfter(last.end))) {
                out[out.size - 1] = Period(last.start, maxOf(last.end, p.end).let { if (days(last.start, it) > 20) last.start.plusDays(20) else it })
                if (p.start != last.start) merged++
            } else out += p
        }
        if (merged > 0) notices += "Hay reglas registradas con menos de 10 días de separación; se han tratado como una sola. Revisa el calendario si no es correcto."
        return out
    }

    private fun healthNotices(
        lengths: List<Int>, labeling: Labeling, periods: List<Period>, today: LocalDate,
        age: Int?, mode: Mode, notices: MutableList<String>,
    ) {
        if (mode == Mode.PREGNANCY || mode == Mode.HORMONAL_CONTRACEPTION || mode == Mode.POSTPARTUM) return
        // Posible olvido en los últimos ciclos.
        val n = lengths.size
        for (j in maxOf(0, n - 3) until n) {
            val k = labeling.missedK[j] ?: continue
            val proposed = periods[j].start.plusDays(Math.round(lengths[j].toDouble() / k))
            notices += "El ciclo de ${lengths[j]} días que empezó el ${periods[j].start.format(DAY)} parece más largo de lo habitual. " +
                "¿Olvidaste registrar una regla hacia el ${proposed.format(DAY)}? Mientras tanto no se usa para las predicciones."
        }
        val countable = lengths.filterIndexed { i, _ -> labeling.labels[i].q > 0 }
        val last6 = countable.takeLast(6)
        val (lo, hi) = if (age != null && age < 18) 21 to 45 else 24 to 38
        if (last6.count { it < lo || it > hi } >= 3)
            notices += "Varios de tus últimos ciclos están fuera del rango habitual ($lo–$hi días). Es solo informativo; consulta a un profesional si te preocupa."
        val since6 = today.minusMonths(6) // FIGO, revisión de 2023
        val recent = lengths.filterIndexed { i, _ -> labeling.labels[i].q > 0 && periods[i].start.isAfter(since6) }
        val limit = if (age != null && age in 26..41) 7 else 9
        if ((age == null || age in 18..45) && recent.size >= 4 && recent.max() - recent.min() > limit)
            notices += "La diferencia entre tu ciclo más corto y el más largo de los últimos 6 meses supera los $limit días. Es solo informativo; consulta a un profesional si te preocupa."
        periods.lastOrNull()?.let { last ->
            val since = days(last.start, today)
            if (since > 90) notices += "Han pasado más de 90 días desde tu última regla registrada. Consulta a un profesional si te preocupa."
            else if (mode == Mode.PERIMENOPAUSE && since >= 60)
                notices += "Llevas $since días sin regla. En la transición a la menopausia es frecuente; consulta a un profesional si te preocupa."
            if (last.end.isBefore(today) && days(last.start, last.end) + 1 > 8)
                notices += "Tu última regla duró más de 8 días. Con coágulos grandes o si necesitas cambiarte cada menos de 2 horas, no esperes; consulta a un profesional si te preocupa."
        }
    }

    private fun days(a: LocalDate, b: LocalDate) = ChronoUnit.DAYS.between(a, b).toInt()
    private fun fmt(x: Double) = String.format(ES, "%.1f", x)
}
