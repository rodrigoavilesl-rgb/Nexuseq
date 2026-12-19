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
