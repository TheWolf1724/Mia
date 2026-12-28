package io.github.thewolf1724.mia.engine

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/** Utilidades numéricas del motor (Kotlin puro, sin dependencias). */
internal object Num {
    private val LANCZOS = doubleArrayOf(
        0.99999999999980993, 676.5203681218851, -1259.1392167224028, 771.32342877765313,
        -176.61502916214059, 12.507343278686905, -0.13857109526572012,
        9.9843695780195716e-6, 1.5056327351493116e-7,
    )

    /** ln Γ(x) para x > 0 (aproximación de Lanczos, g = 7). */
    fun lnGamma(x: Double): Double {
        if (x < 0.5) return ln(Math.PI / kotlin.math.sin(Math.PI * x)) - lnGamma(1 - x)
        val xx = x - 1
        var a = LANCZOS[0]
        val t = xx + 7.5
        for (i in 1 until 9) a += LANCZOS[i] / (xx + i)
        return 0.5 * ln(2 * Math.PI) + (xx + 0.5) * ln(t) - t + ln(a)
    }

    /** Beta incompleta regularizada I_x(a, b) (fracción continua de Lentz). */
    fun regIncBeta(a: Double, b: Double, x: Double): Double {
        if (x <= 0.0) return 0.0
        if (x >= 1.0) return 1.0
        val lnFront = lnGamma(a + b) - lnGamma(a) - lnGamma(b) + a * ln(x) + b * ln(1 - x)
        return if (x < (a + 1) / (a + b + 2)) exp(lnFront) * betaCf(a, b, x) / a
        else 1 - exp(lnFront) * betaCf(b, a, 1 - x) / b
    }

    private fun betaCf(a: Double, b: Double, x: Double): Double {
        val tiny = 1e-300
        var c = 1.0
        var d = 1 - (a + b) * x / (a + 1)
        if (abs(d) < tiny) d = tiny
        d = 1 / d
        var h = d
        for (m in 1..300) {
            val m2 = 2 * m
            var aa = m * (b - m) * x / ((a + m2 - 1) * (a + m2))
            d = 1 + aa * d; if (abs(d) < tiny) d = tiny
            c = 1 + aa / c; if (abs(c) < tiny) c = tiny
            d = 1 / d; h *= d * c
            aa = -(a + m) * (a + b + m) * x / ((a + m2) * (a + m2 + 1))
            d = 1 + aa * d; if (abs(d) < tiny) d = tiny
            c = 1 + aa / c; if (abs(c) < tiny) c = tiny
            d = 1 / d
            val del = d * c
            h *= del
            if (abs(del - 1) < 1e-14) break
        }
        return h
    }

    fun softmax(xs: List<Double>): List<Double> {
        val m = xs.max()
        val e = xs.map { exp(it - m) }
        val s = e.sum()
        return e.map { it / s }
    }
}

/** t de Student con localización y escala. */
internal data class StudentT(val df: Double, val loc: Double, val scale: Double) {
    fun logPdf(x: Double): Double {
        val z = (x - loc) / scale
        return Num.lnGamma((df + 1) / 2) - Num.lnGamma(df / 2) - 0.5 * ln(df * Math.PI) - ln(scale) -
            (df + 1) / 2 * ln(1 + z * z / df)
    }

    /** P(X > x), calculada sin cancelación en la cola derecha. */
    fun sf(x: Double): Double {
        val z = (x - loc) / scale
        val tail = 0.5 * Num.regIncBeta(df / 2, 0.5, df / (df + z * z))
        return if (z >= 0) tail else 1 - tail
    }

    fun cdf(x: Double): Double = 1 - sf(x)

    /** Cuantil p (bisección sobre la cdf; precisión ~1e-9 en unidades de escala). */
    fun quantile(p: Double): Double {
        require(p > 0 && p < 1)
        var lo = -1e4; var hi = 1e4
        repeat(120) {
            val mid = (lo + hi) / 2
            if (cdf(loc + mid * scale) < p) lo = mid else hi = mid
        }
        return loc + (lo + hi) / 2 * scale
    }

    /** Cuantil p de la distribución condicionada a X > d (t truncada por la izquierda). */
    fun truncatedQuantile(d: Double, p: Double): Double {
        val sd = sf(d)
        if (sd <= 1e-300) return d + p * scale // cola numéricamente agotada: aproximación mínima
        val target = sd * (1 - p)
        var lo = d; var hi = max(d, loc) + 1e4 * scale
        repeat(200) {
            val mid = (lo + hi) / 2
            if (sf(mid) > target) lo = mid else hi = mid
        }
        return (lo + hi) / 2
    }
}

/** Parámetros Normal–Inversa-Gamma (diseño §4). */
internal data class Nig(val mu: Double, val kappa: Double, val alpha: Double, val beta: Double) {
    val df get() = 2 * alpha
    /** Escala de la predictiva t de la próxima observación. */
    val scale get() = sqrt(beta * (kappa + 1) / (alpha * kappa))
    /** Varianza intrapersonal estimada (σ̂²). */
    val sigma2 get() = beta / (alpha - 1)
    fun predictive() = StudentT(df, mu, scale)

    /** Predictiva aproximada de la suma de k observaciones: varianza k·σ̂² + k²·Var(μ). */
    fun sumPredictive(k: Int): StudentT =
        StudentT(df, k * mu, sqrt(beta / alpha * (k + k.toDouble() * k / kappa)))
}

/** Posterior NIG con pesos (Murphy 2007, n sustituido por n_w). */
internal fun posterior(prior: Nig, xs: List<Double>, ws: List<Double>): Nig {
    val n = ws.sum()
    if (n < 1e-9) return prior
    val xb = xs.zip(ws).sumOf { (x, w) -> w * x } / n
    val s = xs.zip(ws).sumOf { (x, w) -> w * (x - xb) * (x - xb) }
    val kN = prior.kappa + n
    return Nig(
        mu = (prior.kappa * prior.mu + n * xb) / kN,
        kappa = kN,
        alpha = prior.alpha + n / 2,
        beta = prior.beta + s / 2 + prior.kappa * n * (xb - prior.mu).pow(2) / (2 * kN),
    )
}

/** Peso por recencia: edad 0 = observación más reciente; h = vida media (∞ = sin pesos). */
internal fun recencyWeight(age: Int, halfLife: Double): Double =
    if (halfLife.isInfinite()) 1.0 else 0.5.pow(age / halfLife)
