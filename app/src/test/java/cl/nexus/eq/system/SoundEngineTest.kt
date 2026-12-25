package cl.nexus.eq.system

import cl.nexus.eq.dsp.EqMath
import cl.nexus.eq.dsp.Loudness
import cl.nexus.eq.presets.Presets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundEngineTest {
    private fun peak(p: EnginePlan) = EqMath.responseDb(p.filters, 48000.0).maxOrNull()!! + p.inputGainDb

    @Test fun noPreset_canClip_evenWithAdaptiveLoudness() {
        for (p in Presets.all) for (vol in listOf(0.0, 20.0, 45.0)) {
            val plan = SoundEngine.plan(SoundState(p.filters, adaptive = true), vol)
            assertTrue("${p.id}@$vol ${peak(plan)}", peak(plan) <= 0.05)
        }
    }

    @Test fun adaptive_growsAsVolumeDrops_andStops() {
        fun low(a: Double) = SoundEngine.adaptiveFilters(a).firstOrNull()?.gainDb ?: 0.0
        assertEquals(0.0, low(0.0), 0.0); assertEquals(0.0, low(6.0), 0.0)
        assertTrue(low(20.0) in 2.5..4.0); assertTrue(low(30.0) > low(20.0)); assertEquals(6.0, low(60.0), 0.0)
    }

    @Test fun compare_playsOriginal_atSameLoudness_withoutClipping() {
        for (p in Presets.all) {
            val on = SoundEngine.plan(SoundState(p.filters)); val off = SoundEngine.plan(SoundState(p.filters, bypass = true))
            assertTrue(off.filters.isEmpty()); assertTrue(off.inputGainDb <= 0.0); assertFalse(off.compress)
            assertEquals(p.id, on.inputGainDb + Loudness.gainDb(p.filters), off.inputGainDb, 0.05)
        }
    }

    @Test fun pure_leavesDynamicsAlone_untilAmplified() {
        val calm = SoundEngine.plan(SoundState()); assertFalse(calm.compress); assertEquals(-1.0, calm.limiterDb, 0.0)
        val hot = SoundEngine.plan(SoundState(ampDb = 6.0)); assertTrue(hot.compress); assertEquals(SoundEngine.HOT_LIMIT, hot.limiterDb, 0.0)
        assertEquals(12.0, SoundEngine.plan(SoundState(preampDb = 6.0, autoPreamp = false, ampDb = 12.0)).inputGainDb, 0.0)
    }

    @Test fun loudness_ofFlat6dBShelfEverywhere() = assertEquals(0.0, Loudness.gainDb(emptyList()), 0.0)

    @Test fun spectrum_putsToneInItsBand() {
        val fft = ByteArray(1024); val k = (1000.0 / (48000.0 / 1024)).toInt(); fft[2 * k] = 120
        val l = SpectrumMath.levels(fft, 48000.0, 24)
        val hot = l.indices.maxByOrNull { l[it] }!!
        assertTrue("banda $hot", hot in 11..14); assertTrue(l[hot] > 0.8f); assertTrue(l[2] < 0.1f)
    }
}
