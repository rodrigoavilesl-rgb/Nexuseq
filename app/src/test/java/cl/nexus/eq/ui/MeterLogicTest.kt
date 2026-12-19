package cl.nexus.eq.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class MeterLogicTest {
    @Test fun silence_lightsNothing() = assertEquals(0, litSegments(-90.0))
    @Test fun fullScale_lightsAll() = assertEquals(24, litSegments(0.0))
    @Test fun minus30_lightsHalf() = assertEquals(12, litSegments(-30.0))
    @Test fun overshoot_isClamped() = assertEquals(24, litSegments(5.0))
    @Test fun nan_lightsNothing() = assertEquals(0, litSegments(Double.NaN))

    @Test fun zones_followLimiterCeiling() {
        assertEquals(MeterZone.SAFE, meterZone(-20.0))
        assertEquals(MeterZone.WARM, meterZone(-6.0))
        assertEquals(MeterZone.WARM, meterZone(-3.0))
        assertEquals(MeterZone.HOT, meterZone(-1.15))
        assertEquals(MeterZone.HOT, meterZone(-1.0))
    }

    @Test fun segmentColors_goSafeWarmHot() {
        assertEquals(MeterZone.SAFE, segmentZone(0))
        assertEquals(MeterZone.SAFE, segmentZone(20))
        assertEquals(MeterZone.WARM, segmentZone(21))
        assertEquals(MeterZone.WARM, segmentZone(22))
        assertEquals(MeterZone.HOT, segmentZone(23))
    }
}
