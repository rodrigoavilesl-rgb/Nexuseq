package cl.nexus.eq.system

import cl.nexus.eq.dsp.FilterSpec
import cl.nexus.eq.dsp.FilterType
import org.junit.Assert.assertEquals
import org.junit.Test

class SystemEqBridgeTest {
    @Test fun update_storesFullChain_andNotifiesListeners() {
        var calls = 0
        val l = { calls++; Unit }
        SystemEqBridge.addListener(l)
        val f = listOf(FilterSpec(FilterType.PEAKING, 1000.0, 3.0, 1.0))
        SystemEqBridge.update(f, -3.0, 6.0)
        assertEquals(f, SystemEqBridge.snapshot.filters)
        assertEquals(-3.0, SystemEqBridge.snapshot.preampDb, 0.0)
        assertEquals(6.0, SystemEqBridge.snapshot.ampDb, 0.0)
        assertEquals(1, calls)
        SystemEqBridge.removeListener(l)
        SystemEqBridge.update(emptyList(), 0.0, 0.0)
        assertEquals(1, calls)
    }

    @Test fun sessionCount_isPublished() {
        SystemEqBridge.publishSessionCount(2)
        assertEquals(2, SystemEqBridge.sessionCount)
        SystemEqBridge.publishSessionCount(0)
        assertEquals(0, SystemEqBridge.sessionCount)
    }

    @org.junit.Test
    fun effects_are_clamped_and_notify() {
        var calls = 0
        val l: () -> Unit = { calls++ }
        SystemEqBridge.addListener(l)
        SystemEqBridge.updateEffects(5000, -20)
        org.junit.Assert.assertEquals(1000, SystemEqBridge.spaceStrength)
        org.junit.Assert.assertEquals(0, SystemEqBridge.bassStrength)
        org.junit.Assert.assertEquals(1, calls)
        SystemEqBridge.removeListener(l)
        SystemEqBridge.updateEffects(0, 0)
    }
}
