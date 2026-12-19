package cl.nexus.eq.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.math.abs

class EqMathTest {
    private fun db(spec: FilterSpec, f: Double, fs: Double) =
        EqMath.magnitudeDb(EqMath.coeffs(spec, fs), f, fs)

    @Test fun peakingPlus6At1kHz_gives6dB_atAllHiResRates() {
        val spec = FilterSpec(FilterType.PEAKING, 1000.0, 6.0, 1.0)
        for (fs in listOf(44100.0, 48000.0, 96000.0, 192000.0)) {
            assertEquals("fs=$fs", 6.0, db(spec, 1000.0, fs), 0.05)
        }
    }

    @Test fun highpass80Hz_cutsAt80Hz_andPassesAt10kHz() {
        val spec = FilterSpec(FilterType.HIGHPASS, 80.0, 0.0, 0.707)
        assertEquals(-3.0, db(spec, 80.0, 48000.0), 0.2)
        assertEquals(0.0, db(spec, 10000.0, 48000.0), 0.1)
    }

    @Test fun frequencyAboveNyquist_throws() {
        try {
            EqMath.coeffs(FilterSpec(FilterType.PEAKING, 30000.0, 3.0, 1.0), 48000.0)
            fail("esperaba IllegalArgumentException")
        } catch (_: IllegalArgumentException) {
        }
    }

    @Test fun invalidQ_throws() {
        try {
            EqMath.coeffs(FilterSpec(FilterType.PEAKING, 1000.0, 3.0, 0.0), 48000.0)
            fail("esperaba IllegalArgumentException")
        } catch (_: IllegalArgumentException) {
        }
    }

    @Test fun autoPreampOfPeakingPlus6_isMinus6() {
        val f = listOf(FilterSpec(FilterType.PEAKING, 1000.0, 6.0, 1.0))
        assertEquals(-6.0, EqMath.autoPreampDb(f, 48000.0), 0.1)
    }

    @Test fun highFrequencyPeakingIsStableAt192kHz() {
        val c = EqMath.coeffs(FilterSpec(FilterType.PEAKING, 16000.0, 6.0, 1.41), 192000.0)
        // polos de z^2 + a1 z + a2 dentro del círculo unidad: |a2| < 1 y |a1| < 1 + a2
        assertTrue(abs(c.a2) < 1.0)
        assertTrue(abs(c.a1) < 1.0 + c.a2)
    }

    @Test fun bandsToFilters_makesTenPeakingFilters() {
        val f = EqMath.bandsToFilters(DoubleArray(10) { it.toDouble() }, 1.41)
        assertEquals(10, f.size)
        assertEquals(31.0, f.first().freq, 0.0)
        assertEquals(9.0, f.last().gainDb, 0.0)
    }

    @Test fun logGrid_isMonotonicAndSpansRange() {
        val g = EqMath.logGrid(256, 20.0, 20000.0)
        assertEquals(256, g.size)
        assertEquals(20.0, g.first(), 1e-9)
        assertEquals(20000.0, g.last(), 1e-6)
        for (i in 1 until g.size) assertTrue(g[i] > g[i - 1])
    }
}
