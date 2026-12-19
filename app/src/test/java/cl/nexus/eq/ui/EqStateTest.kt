package cl.nexus.eq.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class EqStateTest {
    @Test fun totalGain_sumsPreampAndAmp() = assertEquals(6.0, totalGainDb(-6.0, 12.0), 0.0)
    @Test fun totalGain_isCappedAtPlus12() = assertEquals(12.0, totalGainDb(3.0, 12.0), 0.0)
    @Test fun totalGain_zero() = assertEquals(0.0, totalGainDb(0.0, 0.0), 0.0)
    @Test fun clampAmp_limitsToRange() {
        assertEquals(12.0, clampAmp(15.0), 0.0)
        assertEquals(0.0, clampAmp(-2.0), 0.0)
        assertEquals(7.5, clampAmp(7.5), 0.0)
    }
    @Test fun clampAmp_stepsOfHalfDb() = assertEquals(7.5, snapAmp(7.62), 0.0)
}

class BuildChainTest {
    private fun base(n: Int) = List(n) { cl.nexus.eq.dsp.FilterSpec(cl.nexus.eq.dsp.FilterType.PEAKING, 100.0 + it, 1.0, 1.0) }

    @Test fun flatBands_addNoFilters() = assertEquals(0, buildChain(emptyList(), DoubleArray(10)).size)

    @Test fun onlyNonZeroBands_areIncluded() {
        val g = DoubleArray(10).also { it[5] = 3.0 }
        val c = buildChain(emptyList(), g)
        assertEquals(1, c.size)
        assertEquals(1000.0, c[0].freq, 0.0)
        assertEquals(3.0, c[0].gainDb, 0.0)
    }

    @Test fun truncatesToTwenty_keepingBaseFirst() {
        val c = buildChain(base(15), DoubleArray(10) { 1.0 })
        assertEquals(20, c.size)
        assertEquals(base(15), c.take(15))
    }

    @Test fun autoEqWithTwentyFilters_isNotExceeded() = assertEquals(20, buildChain(base(20), DoubleArray(10) { 1.0 }).size)
}
