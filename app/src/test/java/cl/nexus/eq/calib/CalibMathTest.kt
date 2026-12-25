package cl.nexus.eq.calib

import cl.nexus.eq.dsp.Biquad
import cl.nexus.eq.dsp.EqMath
import cl.nexus.eq.dsp.FilterSpec
import cl.nexus.eq.dsp.FilterType
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt

/** Parlante, pieza, ruido y retardo Bluetooth simulados: se conoce el defecto exacto y se mide cuánto se corrige. */
class CalibMathTest {
    private val sweep = CalibMath.sweep(6.0)
    private val flaws = listOf(FilterSpec(FilterType.PEAKING, 900.0, 5.0, 1.2), FilterSpec(FilterType.PEAKING, 3200.0, -5.0, 1.5), FilterSpec(FilterType.HIGHPASS, 120.0))

    private fun noise(n: Int, a: Double, seed: Long): FloatArray { val r = Random(seed); return FloatArray(n) { (a * r.nextGaussian()).toFloat() } }

    private fun record(noise: Double, seed: Int, sp: List<FilterSpec> = flaws): FloatArray {
        val b = sp.map { Biquad(EqMath.coeffs(it, 48000.0)) }
        val o = DoubleArray(sweep.size + 48000); val d = 7000 + seed * 900
        for (i in sweep.indices) {
            var v = sweep[i].toDouble() * 0.4; for (q in b) v = q.process(v)
            for ((t, g) in listOf(0 to 1.0, 230 + seed * 40 to 0.3, 610 + seed * 70 to 0.2)) if (i + d + t < o.size) o[i + d + t] += v * g
        }
        val n = noise(o.size, noise, seed.toLong())
        return FloatArray(o.size) { (o[it] + n[it]).toFloat() }
    }

    private fun takes(n: Double) = (1..3).map { CalibMath.take(noise(72000, n, 50L + it), record(n, it), sweep) }

    private fun uneven(c: DoubleArray): Double { val i = CalibMath.CENTERS.indices.filter { CalibMath.CENTERS[it] in 250.0..9000.0 }; val m = i.sumOf { c[it] } / i.size; return sqrt(i.sumOf { (c[it] - m).pow(2) } / i.size) }

    @Test fun correction_reducesTheFlaw_byAtLeastAThird() {
        val r = CalibMath.solve(takes(0.001))
        val before = EqMath.responseDb(flaws, 48000.0, CalibMath.CENTERS); val fix = EqMath.responseDb(r.filters, 48000.0, CalibMath.CENTERS)
        val a = uneven(before); val b = uneven(DoubleArray(before.size) { before[it] + fix[it] })
        assertTrue("$a → $b", b < a * 0.67); assertTrue("dispersión ${r.spreadDb}", r.spreadDb < 2.0)
    }

    @Test fun correction_isCautious() {
        val f = CalibMath.solve(takes(0.001)).filters
        assertTrue(f.size <= 5)
        val r = EqMath.responseDb(f, 48000.0, doubleArrayOf(50.0, 80.0)); assertTrue(r.all { abs(it) < 0.5 })
        assertTrue(EqMath.responseDb(f, 48000.0, CalibMath.CENTERS).max() <= 3.5)
    }

    @Test fun badTakes_areExplained() {
        assertNotNull(CalibMath.problem(CalibMath.take(FloatArray(72000), FloatArray(336000), sweep), 0f))
        assertNotNull(CalibMath.problem(CalibMath.take(noise(72000, 0.3, 1), noise(336000, 0.3, 2), sweep), 0.9f))
        assertNotNull(CalibMath.problem(takes(0.001)[0], 0.99f))
        assertNull(CalibMath.problem(takes(0.001)[0], 0.4f))
    }
}
