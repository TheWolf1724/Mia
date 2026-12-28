package io.github.thewolf1724.mia.engine

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Random
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Evaluación progresiva en el tiempo (§9) con usuarias SINTÉTICAS de semilla fija (§9.2, simplificado).
 * Compara el motor con «28 días fijos» y «media de los últimos 3 ciclos».
 */
class SyntheticEvaluationTest {
    private data class User(val starts: List<LocalDate>)

    private fun generate(n: Int, seed: Long): List<User> {
        val r = Random(seed)
        fun t5() = r.nextGaussian() / sqrt((1..5).sumOf { val g = r.nextGaussian(); g * g } / 5)
        return List(n) { u ->
            val profile = r.nextDouble()
            var mu: Double; var sigma: Double; var drift = 0.0; var sigmaGrowth = 0.0
            when {
                profile < 0.60 -> { mu = 29.3 + 2.5 * r.nextGaussian(); sigma = exp(ln(2.0) + 0.5 * r.nextGaussian()) }
                profile < 0.75 -> { mu = 35 + 10 * r.nextDouble(); sigma = 6 + 4 * r.nextDouble() }           // tipo SOP
                profile < 0.85 -> { mu = 27 + 2 * r.nextGaussian(); sigma = 2.5; drift = -0.1; sigmaGrowth = 0.15 } // perimenopausia
                else -> { mu = 31 + 3 * r.nextGaussian(); sigma = exp(ln(3.0) + 0.4 * r.nextGaussian()) }    // adolescente
            }
            sigma = sigma.coerceIn(0.5, 10.0)
            var s = LocalDate.of(2023, 1, 1).plusDays(r.nextInt(60).toLong())
            val trueStarts = mutableListOf(s)
            repeat(26) { j ->
                var l = (mu + drift * j + (sigma + sigmaGrowth * j) * t5()).roundToInt()
                if (r.nextDouble() < 0.03) l = 40 + r.nextInt(31)
                if (sigmaGrowth > 0 && r.nextDouble() < 0.05) l = 60 + r.nextInt(40)
                s = s.plusDays(l.coerceIn(15, 120).toLong()); trueStarts += s
            }
            // Olvidos de registro (5 %): se pierde un inicio y el ciclo observado es la suma de dos.
            val observed = trueStarts.filterIndexed { i, _ -> i == 0 || r.nextDouble() >= 0.05 }
            User(observed)
        }
    }

    @Test fun motorBateALasLineasBase() {
        val users = generate(2000, seed = 20261228L)
        var n = 0; var errModel = 0.0; var err28 = 0.0; var err3 = 0.0
        var in80 = 0; var in95 = 0; var hit2 = 0
        val trancheErr = DoubleArray(5); val trancheErr3 = DoubleArray(5); val trancheN = IntArray(5)
        for (u in users) {
            val periods = u.starts.map { Period(it, it.plusDays(4)) }
            for (j in 0 until periods.size - 1) {
                val today = u.starts[j]
                val actual = u.starts[j + 1]
                val f = CyclePredictor.predict(EngineInput(periods.subList(0, j + 1)), today)
                val next = f.upcoming.first()
                val e = abs(ChronoUnit.DAYS.between(next.periodStart, actual)).toDouble()
                val e28 = abs(ChronoUnit.DAYS.between(today.plusDays(28), actual)).toDouble()
                val past = (maxOf(0, j - 3) until j).map { ChronoUnit.DAYS.between(u.starts[it], u.starts[it + 1]).toDouble() }
                val mean3 = if (past.isEmpty()) 28.0 else past.average()
                val e3 = abs(ChronoUnit.DAYS.between(today.plusDays(mean3.roundToInt().toLong()), actual)).toDouble()
                errModel += e; err28 += e28; err3 += e3; n++
                if (actual in next.range80) in80++
                if (actual in next.range95) in95++
                if (e <= 2) hit2++
                val tr = when (j) { 0 -> 0; in 1..2 -> 1; in 3..5 -> 2; in 6..11 -> 3; else -> 4 }
                trancheErr[tr] += e; trancheErr3[tr] += e3; trancheN[tr]++
            }
        }
        val mae = errModel / n; val mae28 = err28 / n; val mae3 = err3 / n
        val cov80 = in80.toDouble() / n; val cov95 = in95.toDouble() / n
        println("EVAL predicciones=$n MAE motor=%.3f  28 fijos=%.3f  media últimos 3=%.3f".format(mae, mae28, mae3))
        println("EVAL cobertura IC80=%.3f IC95=%.3f  acierto ±2 días=%.3f".format(cov80, cov95, hit2.toDouble() / n))
        val names = listOf("0", "1-2", "3-5", "6-11", ">=12")
        for (i in 0 until 5) println("EVAL tramo ${names[i]} ciclos: MAE motor=%.3f media3=%.3f (n=%d)".format(
            trancheErr[i] / trancheN[i], trancheErr3[i] / trancheN[i], trancheN[i]))
        assertTrue(mae < mae28, "MAE $mae no bate a 28 fijos ($mae28)")
        assertTrue(mae < mae3, "MAE $mae no bate a media de 3 ($mae3)")
        assertTrue(cov80 in 0.70..0.90, "cobertura IC80 $cov80")
        assertTrue(cov95 in 0.85..0.98, "cobertura IC95 $cov95")
    }
}
