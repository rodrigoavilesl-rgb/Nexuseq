package cl.nexus.eq.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

class HiResCoreTest {
    private fun db(x: Double) = 20 * log10(max(x, 1e-12))

    private fun tone(x: DoubleArray, f: Double, fs: Int): Double {
        var a = 0.0; var b = 0.0; var w = 0.0
        for (i in x.indices) { val k = 0.5 - 0.5 * cos(2 * PI * i / x.size); w += k; a += k * x[i] * cos(2 * PI * f * i / fs); b += k * x[i] * sin(2 * PI * f * i / fs) }
        return 2 * hypot(a, b) / w
    }

    private fun run(c: DacConfig, fs: Double = 44100.0, n: Int = 22050, filters: List<FilterSpec> = emptyList(), pre: Double = 0.0, src: (Int) -> Double): Pair<HiResCore, DoubleArray> {
        val h = HiResCore(fs, 2, c); h.setChain(filters, pre)
        val o = ArrayList<Double>()
        for (i in 0 until n) { val v = src(i); h.process(doubleArrayOf(v, v), 0) { o.add(it[0]) } }
        return h to o.drop(o.size / 2).toDoubleArray()
    }

    @Test fun oversampling_isTransparentTo20k_andKillsImages() {
        for (l in listOf(2, 4)) for (f in listOf(100.0, 1000.0, 15000.0, 20000.0)) for (fir in listOf(DacFilter.LINEAL, DacFilter.MINIMA)) {
            val (h, o) = run(DacConfig(l, fir)) { 0.5 * sin(2 * PI * f * it / 44100) }
            assertEquals("$fir ${l}x $f", db(0.5), db(tone(o, f, h.outRate)), 0.05)
            assertTrue("$fir ${l}x imagen de $f", db(tone(o, 44100 - f, h.outRate)) < -95)
        }
    }

    @Test fun outputRate_neverExceeds192k() {
        assertEquals(4, HiResCore.effectiveFactor(44100, 4)); assertEquals(2, HiResCore.effectiveFactor(96000, 4)); assertEquals(1, HiResCore.effectiveFactor(192000, 4))
    }

    @Test fun limiter_catchesIntersamplePeaks() {
        var p = 0.0
        val h = HiResCore(44100.0, 2, DacConfig(4)); h.setChain(emptyList(), 0.0)
        // Muestras a 0,99 pero onda reconstruida a 1,40 (+2,9 dB): el caso típico de un máster muy fuerte.
        for (i in 0 until 22050) { val v = 0.99 * sqrt(2.0) * sin(2 * PI * i / 4 + PI / 4); h.process(doubleArrayOf(v, v), 0) { p = max(p, abs(it[0])) } }
        assertTrue("pico ${db(p)}", db(p) <= -0.99)
    }

    @Test fun limiter_holdsCeiling_withNoiseAndHugeBoost() {
        val r = java.util.Random(1); var p = 0.0
        val h = HiResCore(48000.0, 2, DacConfig(2)); h.setChain(listOf(FilterSpec(FilterType.PEAKING, 1000.0, 12.0, 1.0)), 12.0)
        repeat(96000) { val v = r.nextGaussian() * 0.3; h.process(doubleArrayOf(v, -v / 2), 0) { p = max(p, max(abs(it[0]), abs(it[1]))) } }
        assertTrue(db(p) <= -0.99)
    }

    @Test fun tube_addsMostlySecondHarmonic_withoutDc() {
        val (h, o) = run(DacConfig(4, tube = 1.0)) { 0.8 * sin(2 * PI * 1000 * it / 44100) }
        val h1 = db(tone(o, 1000.0, h.outRate)); val h2 = db(tone(o, 2000.0, h.outRate)) - h1; val h3 = db(tone(o, 3000.0, h.outRate)) - h1
        assertTrue("H2 $h2", h2 in -40.0..-28.0); assertTrue("H3 $h3 < H2", h3 < h2 - 8); assertTrue(abs(o.average()) < 1e-4)
    }

    @Test fun crossfeed_bleedsBass_keepsMono_andWidthZeroIsMono() {
        val h = HiResCore(48000.0, 2, DacConfig(1, crossfeed = 1.0)); h.setChain(emptyList(), 0.0)
        var r = 0.0
        for (i in 0 until 24000) h.process(doubleArrayOf(0.5 * sin(2 * PI * 200 * i / 48000), 0.0), 0) { if (i > 4000) r = max(r, abs(it[1])) }
        assertTrue(db(r) in -16.0..-11.0)
        val (_, mono) = run(DacConfig(1, crossfeed = 1.0)) { 0.5 * sin(2 * PI * 200 * it / 44100) }
        assertEquals(db(0.5), db(mono.maxOf { abs(it) }), 0.7)
        val w = HiResCore(48000.0, 2, DacConfig(1, width = 0.0)); w.setChain(emptyList(), 0.0)
        for (i in 0 until 500) w.process(doubleArrayOf(0.3, -0.1), 0) { assertEquals(it[0], it[1], 1e-12) }
    }

    @Test fun eq_isAppliedInTheChain() {
        val (h, o) = run(DacConfig(2), filters = listOf(FilterSpec(FilterType.PEAKING, 1000.0, 6.0, 1.0)), pre = -6.0) { 0.4 * sin(2 * PI * 1000 * it / 44100) }
        assertEquals(db(0.4), db(tone(o, 1000.0, h.outRate)), 0.05)
    }
}
