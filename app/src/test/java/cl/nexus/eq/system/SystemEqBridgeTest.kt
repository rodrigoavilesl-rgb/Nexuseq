package cl.nexus.eq.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemEqBridgeTest {
    @Test fun update_storesState_clampsEffects_andNotifies() {
        var calls = 0
        val l: () -> Unit = { calls++ }
        SystemEqBridge.addListener(l)
        SystemEqBridge.update(SoundState(ampDb = 6.0), 5000, -20)
        assertTrue(SystemEqBridge.ready)
        assertEquals(6.0, SystemEqBridge.sound.ampDb, 0.0)
        assertEquals(1000, SystemEqBridge.spaceStrength)
        assertEquals(0, SystemEqBridge.bassStrength)
        assertEquals(1, calls)
        SystemEqBridge.removeListener(l)
        SystemEqBridge.update(SoundState(), 0, 0)
        assertEquals(1, calls)
    }

    @Test fun sessions_arePublished() {
        SystemEqBridge.publishSessions(listOf(11, 22))
        assertEquals(2, SystemEqBridge.sessionCount); assertEquals(22, SystemEqBridge.activeSession)
        SystemEqBridge.publishSessions(emptyList())
        assertEquals(0, SystemEqBridge.sessionCount); assertEquals(0, SystemEqBridge.activeSession)
    }
}
