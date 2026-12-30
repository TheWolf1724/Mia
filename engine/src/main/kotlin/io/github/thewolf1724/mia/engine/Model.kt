package io.github.thewolf1724.mia.engine

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.ln

internal const val ALGO_VERSION = "0.3.0"

/** Calidad de un ciclo cerrado (diseño §2 y §5). */
internal enum class Quality(val q: Double) {
    VALID(1.0), ATYPICAL(0.3), MISSED(0.0),
    /** Pausa muy larga (> 120 días: embarazo, lactancia, amenorrea): no se usa ni se pregunta. */
    EXCLUDED(0.0),
}

internal data class Labeling(
    val labels: List<Quality>,
    /** Índice del ciclo en el que se detectó un cambio de patrón (o -1). */
    val patternChangeAt: Int,
    /** Vida media efectiva tras el etiquetado. */
    val halfLife: Double,
    /** Para ciclos MISSED: k más probable (2 o 3). */
    val missedK: Map<Int, Int>,
    /** Referencia de partida; se recentra si los ciclos resultan ser largos de forma sostenida. */
    val prior: Nig,
)

internal object LengthModel {
    val PI_K = doubleArrayOf(0.90, 0.08, 0.02)

    fun prior(mu0: Double = 29.0, kappa0: Double = 0.6, alpha0: Double = 3.0, beta0: Double = 12.5) =
        Nig(mu0, kappa0, alpha0, beta0)

    /**
     * Probabilidad de que un ciclo esconda 1, 2 o 3, aprendida de las respuestas de la persona (idea de Li 2021).
     * Parte de un 10 % con el peso de 20 ciclos (decisión de diseño).
     */
    fun forgetting(forgot: Int, asRecorded: Int): DoubleArray {
        val p = (2.0 + forgot) / (20.0 + forgot + asRecorded)
        return doubleArrayOf(1 - p, 0.8 * p, 0.2 * p)
    }

    /** Ajusta el posterior con los ciclos etiquetados (pesos por recencia × calidad). */
    fun fit(lengths: List<Int>, labels: List<Quality>, prior: Nig, halfLife: Double): Nig {
        val n = lengths.size
        val xs = ArrayList<Double>(n); val ws = ArrayList<Double>(n)
        for (i in 0 until n) {
            val q = labels[i].q
            if (q <= 0) continue
            xs += lengths[i].toDouble()
            ws += recencyWeight(n - 1 - i, halfLife) * q
        }
        return posterior(prior, xs, ws)
    }

    /** Mezcla k ∈ {1,2,3} ciclos (§5.1). Devuelve (k más probable, probabilidad posterior). */
    fun missedCheck(lObs: Int, post: Nig, pi: DoubleArray = PI_K): Pair<Int, Double> {
        val logs = (1..3).map { k -> post.sumPredictive(k).logPdf(lObs.toDouble()) + ln(pi[k - 1]) }
        val p = Num.softmax(logs)
        val k = p.indices.maxBy { p[it] } + 1
        return k to p[k - 1]
    }

    /** Etiquetado secuencial (sin mirar el futuro): olvidos, atípicos y cambio de patrón (§5). */
    fun label(
        lengths: List<Int>, prior: Nig, baseHalfLife: Double, confirmed: Set<Int> = emptySet(), pi: DoubleArray = PI_K,
        paused: Set<Int> = emptySet(),
    ): Labeling {
        val labels = ArrayList<Quality>(lengths.size)
        val missedK = HashMap<Int, Int>()
        var change = -1
        var base = prior
        fun hAt(i: Int) = if (change >= 0 && i - change < 6) baseHalfLife / 2 else baseHalfLife
        for (j in lengths.indices) {
            val l = lengths[j]
            val validIdx = labels.indices.filter { labels[it] == Quality.VALID }
            val post = fit(lengths.subList(0, j), labels, base, hAt(j))
            if (l > 120 || j in paused) { labels += Quality.EXCLUDED; continue }
            // 1) ¿olvido de registro?
            val missed = if (j in confirmed) 0 else if (validIdx.size >= 3) {
                val (k, p) = missedCheck(l, post, pi)
                if (k >= 2 && p >= 0.8) k else 0
            } else if (l > maxOf(50.0, 1.6 * prior.mu)) {
                maxOf(2, Math.round(l / prior.mu).toInt()).coerceAtMost(3)
            } else 0
            if (missed > 0) {
                labels += Quality.MISSED; missedK[j] = missed
                // Tres «olvidos» seguidos y parecidos no son olvidos: es un patrón de ciclos largos.
                val run = (j downTo 0).takeWhile { labels[it] == Quality.MISSED }
                val last = run.take(3).map { lengths[it] }
                if (last.size == 3 && last.max() <= 90 && last.max() - last.min() <= last.min() * 0.2) {
                    fun similar(i: Int) = lengths[i] <= 90 && abs(lengths[i] - l) <= l * 0.2
                    labels.indices.filter { labels[it] == Quality.VALID && !similar(it) }.forEach { labels[it] = Quality.ATYPICAL }
                    run.filter(::similar).forEach { labels[it] = Quality.VALID; missedK.remove(it) }
                    base = prior.copy(mu = median(last.map { it.toDouble() }.sorted()))
                    change = j
                }
                continue
            }
            // 2) ¿atípico? (puntuación robusta sobre los últimos ≤12 válidos)
            var atypical = l < 15 || l > 90
            if (!atypical && validIdx.size >= 4) {
                val recent = validIdx.takeLast(12).map { lengths[it].toDouble() }.sorted()
                val med = median(recent)
                val mad = maxOf(1.0, median(recent.map { abs(it - med) }.sorted()))
                atypical = abs(l - med) / (1.4826 * mad) > 3.5
            }
            labels += if (atypical) Quality.ATYPICAL else Quality.VALID
            // 3) cambio de patrón: ≥3 atípicos (no extremos) entre los últimos 6 ciclos no olvidados
            if (atypical) {
                val lastSix = labels.indices.filter { labels[it].q > 0 }.takeLast(6)
                val atyp = lastSix.filter { labels[it] == Quality.ATYPICAL && lengths[it] in 15..90 }
                if (atyp.size >= 3) {
                    atyp.forEach { labels[it] = Quality.VALID }
                    change = j
                }
            }
        }
        return Labeling(labels, change, hAt(lengths.size - 1), missedK, base)
    }

    private fun median(sorted: List<Double>): Double {
        val n = sorted.size
        return if (n % 2 == 1) sorted[n / 2] else (sorted[n / 2 - 1] + sorted[n / 2]) / 2
    }
}

internal enum class OvulationSource { CALENDAR, TEMPERATURE, LH, LH_TEMPERATURE }

internal object Ovulation {
    /** Días desde el inicio de la regla (el día 1 es 0). */
    private const val EARLIEST = 7

    /** Regla «3 sobre 6»: índice del primer día alto o null (§7.2). */
    fun threeOverSix(temps: List<Double?>): Int? {
        for (i in 6 until temps.size - 2) {
            val previous = temps.subList(i - 6, i).filterNotNull()
            if (previous.size < 5) continue
            val ceiling = previous.max()
            val a = temps[i]; val b = temps[i + 1]; val c = temps[i + 2]
            if (a != null && b != null && c != null && a > ceiling && b > ceiling && c >= ceiling + 0.2 - 1e-9) return i
        }
        return null
    }

    /** Ovulación confirmada entre [from, toExclusive) por temperatura y/o LH (§7.4). */
    fun detect(
        from: LocalDate, toExclusive: LocalDate,
        temps: Map<LocalDate, Double>, lh: Set<LocalDate>,
    ): Pair<LocalDate, OvulationSource>? {
        val n = ChronoUnit.DAYS.between(from, toExclusive).toInt()
        if (n <= 0) return null
        val series = (0 until n).map { temps[from.plusDays(it.toLong())] }
        // Antes del día 8 no se admite como ovulación (decisión de diseño: suele ser un error de lectura).
        val tb = threeOverSix(series)?.let { from.plusDays(it - 1L) }?.takeIf { ChronoUnit.DAYS.between(from, it) >= EARLIEST }
        // Con varios positivos cuenta el primer día del último grupo seguido.
        val tests = lh.filter { ChronoUnit.DAYS.between(from, it) >= EARLIEST - 1 && it.isBefore(toExclusive) }.sorted()
        var surge = tests.lastOrNull()
        for (test in tests.asReversed()) if (ChronoUnit.DAYS.between(test, surge) <= 2) surge = test
        val lhDay = surge?.plusDays(1)
        return when {
            tb != null && lhDay != null && abs(ChronoUnit.DAYS.between(tb, lhDay)) <= 1 -> lhDay to OvulationSource.LH_TEMPERATURE
            tb != null -> tb to OvulationSource.TEMPERATURE
            lhDay != null -> lhDay to OvulationSource.LH
            else -> null
        }
    }
}
