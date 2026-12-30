package io.github.thewolf1724.mia.engine

import java.time.LocalDate
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Casos del diseño (§10). Solo datos ficticios. */
class CyclePredictorTest {
    private val s0 = LocalDate.of(2026, 1, 5)
    private val inf = Double.POSITIVE_INFINITY

    private fun periodsFrom(lengths: List<Int>, start: LocalDate = s0, dur: Int = 5): List<Period> {
        var s = start
        val out = mutableListOf(Period(s, s.plusDays(dur - 1L)))
        for (l in lengths) { s = s.plusDays(l.toLong()); out += Period(s, s.plusDays(dur - 1L)) }
        return out
    }

    private fun near(exp: Double, act: Double, tol: Double, msg: String = "") =
        assertTrue(abs(exp - act) <= tol, "$msg esperado $exp, obtenido $act")

    @Test fun ciclosLargosSeAprenden() {
        val periods = periodsFrom(listOf(55, 56, 54, 55, 57, 55, 54, 56))
        val f = CyclePredictor.predict(EngineInput(periods), periods.last().start)
        assertEquals(8, f.cyclesUsed)
        near(55.0, f.averageCycle!!, 2.0)
    }

    @Test fun cambioACiclosLargos() {
        val periods = periodsFrom(listOf(30, 29, 30, 59, 58, 60, 59, 59))
        val f = CyclePredictor.predict(EngineInput(periods), periods.last().start)
        near(59.0, f.averageCycle!!, 4.0)
    }

    @Test fun sinRegistrosRecientesNoHayVentanaFertil() {
        val periods = periodsFrom(listOf(28, 29, 28))
        val f = CyclePredictor.predict(EngineInput(periods), periods.last().start.plusDays(200))
        assertNull(f.currentFertile)
        assertTrue(f.upcoming.all { it.fertile == null })
    }

    @Test fun cicloLargoPreguntaYSeConfirma() {
        val periods = periodsFrom(listOf(28, 29, 30, 28, 29, 58))
        val today = periods.last().start
        val asked = CyclePredictor.predict(EngineInput(periods), today).forgotten!!
        assertEquals(58, asked.length)
        val after = CyclePredictor.predict(EngineInput(periods, confirmedLong = setOf(asked.start)), today)
        assertNull(after.forgotten)
        assertEquals(6, after.cyclesUsed)
    }

    @Test fun t1_arranqueEnFrio() {
        val p = LengthModel.prior()
        near(29.0, p.mu, 0.01); near(3.333, p.scale, 0.01); near(6.0, p.df, 1e-9)
        val t = p.predictive()
        near(24.2, t.quantile(0.10), 0.05); near(33.8, t.quantile(0.90), 0.05)
        near(20.8, t.quantile(0.025), 0.05); near(37.2, t.quantile(0.975), 0.05)
    }

    @Test fun t2_cincoCiclosSinPesos() {
        val ls = listOf(28, 29, 30, 28, 29)
        val post = LengthModel.fit(ls, ls.map { Quality.VALID }, LengthModel.prior(), inf)
        near(28.82, post.mu, 0.01); near(1.727, post.scale, 0.01); near(11.0, post.df, 1e-9)
        near(26.47, post.predictive().quantile(0.10), 0.05); near(31.18, post.predictive().quantile(0.90), 0.05)
        val f = CyclePredictor.predict(EngineInput(periodsFrom(ls)), periodsFrom(ls).last().start)
        assertEquals(periodsFrom(ls).last().start.plusDays(29), f.upcoming[0].periodStart)
        assertEquals(5, f.cyclesUsed)
    }

    private val doce = listOf(27, 28, 28, 29, 28, 27, 28, 29, 28, 28, 27, 28)

    @Test fun t3_doceCiclosIntervaloMasEstrecho() {
        val post = LengthModel.fit(doce, doce.map { Quality.VALID }, LengthModel.prior(), inf)
        near(27.97, post.mu, 0.01); near(1.354, post.scale, 0.01)
        val ls5 = listOf(28, 29, 30, 28, 29)
        val p5 = LengthModel.fit(ls5, ls5.map { Quality.VALID }, LengthModel.prior(), inf)
        assertTrue(post.scale < p5.scale)
    }

    @Test fun t4_doceCiclosVidaMedia6() {
        val ws = doce.indices.sumOf { recencyWeight(doce.size - 1 - it, 6.0) }
        near(6.87, ws, 0.01)
        val post = LengthModel.fit(doce, doce.map { Quality.VALID }, LengthModel.prior(), 6.0)
        near(27.99, post.mu, 0.01); near(1.579, post.scale, 0.01)
    }

    @Test fun t5_olvidoDeRegistro() {
        val ls = listOf(28, 29, 30, 28, 29, 58)
        val lab = LengthModel.label(ls, LengthModel.prior(), 12.0)
        assertEquals(Quality.MISSED, lab.labels.last())
        val base = LengthModel.fit(ls.dropLast(1), lab.labels.dropLast(1), LengthModel.prior(), 12.0)
        val (k, p) = LengthModel.missedCheck(58, base)
        assertEquals(2, k); assertTrue(p >= 0.8, "p=$p")
        val periods = periodsFrom(ls)
        val f = CyclePredictor.predict(EngineInput(periods), periods.last().start)
        assertEquals(5, f.cyclesUsed)
        near(base.mu, f.averageCycle!!, 0.05, "el olvido no altera μ (solo desplaza un ciclo la edad de los pesos)")
        near(LengthModel.fit(ls, lab.labels, LengthModel.prior(), 12.0).mu, f.averageCycle!!, 1e-9)
        val proposed = periods[5].start.plusDays(29)
        assertTrue(f.notices.any { "Olvidaste" in it && proposed.dayOfMonth.toString() in it }, f.notices.toString())
    }

    @Test fun t7_cambioDePatron() {
        val ls = List(6) { 28 } + List(3) { 40 }
        val partial = LengthModel.label(ls.take(8), LengthModel.prior(), 12.0)
        assertEquals(listOf(Quality.ATYPICAL, Quality.ATYPICAL), partial.labels.takeLast(2))
        val lab = LengthModel.label(ls, LengthModel.prior(), 12.0)
        assertTrue(lab.labels.all { it == Quality.VALID }, lab.labels.toString())
        assertEquals(6.0, lab.halfLife)
        val post = LengthModel.fit(ls, lab.labels, LengthModel.prior(), lab.halfLife)
        assertTrue(post.mu > 32.5, "μ=${post.mu}")
    }

    @Test fun t8_pocosCiclosNoMarcaOlvido() {
        val lab = LengthModel.label(listOf(28, 29, 45), LengthModel.prior(), 12.0)
        assertTrue(lab.labels.last() != Quality.MISSED)
    }

    @Test fun t9_t10_modosSinPrediccion() {
        val periods = periodsFrom(List(6) { 28 })
        val today = periods.last().start.plusDays(10)
        for (mode in listOf(Mode.PREGNANCY, Mode.POSTPARTUM, Mode.HORMONAL_CONTRACEPTION)) {
            val f = CyclePredictor.predict(EngineInput(periods, mode = mode), today)
            assertTrue(f.upcoming.isEmpty(), "$mode")
            assertNull(f.currentFertile); assertNull(f.currentOvulation)
            assertEquals(0, f.daysLate)
            assertTrue(f.notices.isNotEmpty())
        }
        val preg = CyclePredictor.predict(EngineInput(periods, mode = Mode.PREGNANCY), today.plusDays(60))
        assertTrue(preg.notices.any { "Semana 10" in it }, preg.notices.toString())
    }

    @Test fun t11_t12_temperatura() {
        val temps = List(8) { 36.40 } + listOf(36.55, 36.62, 36.70)
        assertEquals(8, Ovulation.threeOverSix(temps))
        val day0 = LocalDate.of(2026, 3, 1)
        val map = temps.indices.associate { day0.plusDays(it.toLong()) to temps[it] }
        assertEquals(day0.plusDays(7), Ovulation.detect(day0, day0.plusDays(20), map, emptySet())!!.first)
        val spiky = List(14) { if (it % 2 == 0) 36.4 else 36.7 }
        assertNull(Ovulation.threeOverSix(spiky))
    }

    @Test fun t13_retraso() {
        val ls = listOf(28, 29, 30, 28, 29)
        val periods = periodsFrom(ls)
        val s = periods.last().start
        val onTime = CyclePredictor.predict(EngineInput(periods), s)
        assertEquals(s.plusDays(33), onTime.upcoming[0].range95.to)
        val today = s.plusDays(35)
        val f = CyclePredictor.predict(EngineInput(periods), today)
        assertEquals(6, f.daysLate)
        assertTrue(f.upcoming[0].periodStart.isAfter(today))
        assertTrue(f.notices.any { "retraso" in it })
        assertEquals(36, f.cycleDay)
        // El retraso pequeño dentro del intervalo también cuenta días, sin aviso alarmante.
        val f2 = CyclePredictor.predict(EngineInput(periods), s.plusDays(31))
        assertEquals(2, f2.daysLate)
        assertTrue(f2.notices.none { "retraso" in it })
    }

    @Test fun t15_cuantilesT() {
        near(1.440, StudentT(6.0, 0.0, 1.0).quantile(0.90), 0.001)
        near(2.201, StudentT(11.0, 0.0, 1.0).quantile(0.975), 0.001)
        near(1.330, StudentT(18.0, 0.0, 1.0).quantile(0.90), 0.001)
        near(2.101, StudentT(18.0, 0.0, 1.0).quantile(0.975), 0.001)
    }

    @Test fun t16_propiedadIntervalos() {
        val rnd = Random(1724)
        repeat(300) {
            val n = rnd.nextInt(0, 20)
            val ls = List(n) { rnd.nextInt(18, 70) }
            val periods = periodsFrom(ls).shuffled(rnd)
            val today = periods.maxOf { it.start }.plusDays(rnd.nextLong(0, 80))
            val f = CyclePredictor.predict(EngineInput(periods), today)
            assertTrue(f.upcoming.size >= 12)
            var prev: LocalDate? = null
            for (c in f.upcoming) {
                assertTrue(c.periodStart in c.range80, "punto dentro de IC80")
                assertTrue(!c.range95.from.isAfter(c.range80.from) && !c.range95.to.isBefore(c.range80.to), "IC80 ⊂ IC95")
                assertTrue(c.periodStart.isAfter(today))
                prev?.let { assertTrue(c.periodStart.isAfter(it)) }
                prev = c.periodStart
                c.fertile?.let { fw -> assertTrue(c.ovulation == fw.to && fw.from.isAfter(c.periodStart)) }
            }
        }
    }

    @Test fun ceroPeriodos() {
        val f = CyclePredictor.predict(EngineInput(emptyList(), typicalCycle = 30), s0)
        assertTrue(f.upcoming.isEmpty()); assertNull(f.cycleDay); assertEquals(0, f.cyclesUsed)
        assertEquals(30.0, f.averageCycle)
        assertTrue(f.notices.any { "primera regla" in it })
    }

    @Test fun unaSolaReglaUsaReferencia() {
        val f = CyclePredictor.predict(EngineInput(listOf(Period(s0, s0.plusDays(4)))), s0.plusDays(3))
        assertEquals(s0.plusDays(29), f.upcoming[0].periodStart)
        assertEquals(4, f.cycleDay)
        assertNotNull(f.currentFertile)
        assertTrue(f.notices.contains(CyclePredictor.DISCLAIMER))
    }

    @Test fun datosFuturosYDesordenados() {
        val ordered = periodsFrom(listOf(28, 29, 30, 28))
        val today = ordered.last().start.plusDays(5)
        val messy = ordered.reversed() + Period(today.plusDays(20), today.plusDays(24)) +
            Period(ordered[2].start.plusDays(2), ordered[2].start.plusDays(3)) // duplicado cercano
        val a = CyclePredictor.predict(EngineInput(ordered), today)
        val b = CyclePredictor.predict(EngineInput(messy), today)
        assertEquals(a.upcoming, b.upcoming)
        assertTrue(b.notices.any { "futura" in it }); assertTrue(b.notices.any { "menos de 10 días" in it })
    }

    @Test fun doceCiclosFuturosConIntervalosCrecientes() {
        val periods = periodsFrom(doce)
        val f = CyclePredictor.predict(EngineInput(periods), periods.last().start.plusDays(3))
        assertTrue(f.upcoming.size >= 12)
        val widths = f.upcoming.map { java.time.temporal.ChronoUnit.DAYS.between(it.range80.from, it.range80.to) }
        assertTrue(widths.last() > widths.first(), widths.toString())
        assertTrue(f.upcoming.all { it.fertile != null && it.ovulation != null })
    }

    @Test fun perimenopausiaSinOvulacionPorCalendario() {
        val periods = periodsFrom(listOf(28, 35, 24, 40))
        val f = CyclePredictor.predict(EngineInput(periods, mode = Mode.PERIMENOPAUSE), periods.last().start.plusDays(5))
        assertTrue(f.upcoming.isNotEmpty())
        assertTrue(f.upcoming.all { it.fertile == null }); assertNull(f.currentFertile)
    }

    @Test fun lhAjustaFaseLutea() {
        val ls = List(6) { 30 }
        val periods = periodsFrom(ls)
        // LH positivo el día 19 de cada ciclo → ovulación día 20 (índice) → fase lútea de 10 días.
        val lh = periods.dropLast(1).map { it.start.plusDays(19) }.toSet()
        val s = periods.last().start
        val f = CyclePredictor.predict(EngineInput(periods, lhPositive = lh), s)
        val base = CyclePredictor.predict(EngineInput(periods), s)
        assertTrue(f.currentOvulation!!.isAfter(base.currentOvulation), "${f.currentOvulation} vs ${base.currentOvulation}")
        // LH del ciclo actual: manda sobre el calendario.
        val g = CyclePredictor.predict(EngineInput(periods, lhPositive = lh + s.plusDays(12)), s.plusDays(14))
        assertEquals(s.plusDays(13), g.currentOvulation)
    }

    @Test fun textosSinPromesasAnticonceptivas() {
        val prohibidas = listOf("día seguro", "días seguros", "sin riesgo", "protección", "anticonceptivo")
        val rnd = Random(7)
        repeat(100) {
            val periods = periodsFrom(List(rnd.nextInt(0, 15)) { rnd.nextInt(20, 65) })
            val mode = Mode.entries[rnd.nextInt(Mode.entries.size)]
            val f = CyclePredictor.predict(EngineInput(periods, mode = mode), periods.last().start.plusDays(rnd.nextLong(0, 120)))
            val text = (f.notices + f.explanation).joinToString(" ").lowercase()
            prohibidas.forEach { assertTrue(it !in text, "texto prohibido '$it': $text") }
        }
    }
}
