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

    /** Causa de la saturación de la v4: el refuerzo grave sumaba nivel sin descontarlo. */
    @Test fun boosts_payForTheirOwnHeadroom() {
        for (p in Presets.all) {
            val plain = SoundEngine.plan(SoundState(p.filters)); val party = SoundEngine.plan(SoundState(p.filters, boost = 100, space = 100))
            assertTrue("${p.id} ${peak(party)}", peak(party) <= -3.9); assertTrue(party.inputGainDb < plain.inputGainDb); assertFalse(party.compress)
        }
        assertTrue(EqMath.responseDb(SoundEngine.boostFilters(100), 48000.0).max() in 7.0..8.05); assertTrue(SoundEngine.boostFilters(0).isEmpty())
    }

    /** Cada paso de limpieza baja el tope de grave que SALE, igual para cualquier preset. */
    @Test fun clean_holdsTheSameBassCeiling_onEveryPreset() {
        for (p in Presets.all) {
            assertEquals(null, SoundEngine.plan(SoundState(p.filters)).lowThresholdDb)
            var last = SoundEngine.plan(SoundState(p.filters)).inputGainDb
            for (c in 1..SoundEngine.MAX_CLEAN) {
                val plan = SoundEngine.plan(SoundState(p.filters, clean = c))
                val g = if (p.filters.isEmpty()) 0.0 else EqMath.responseDb(p.filters, 48000.0, doubleArrayOf(80.0))[0]
                assertEquals(p.id, -9.0 - 3 * c, plan.lowThresholdDb!! + g, 1e-9); assertEquals(last - 1, plan.inputGainDb, 1e-9); last = plan.inputGainDb
            }
        }
        val off = SoundEngine.plan(SoundState(Presets.byId("rock")!!.filters, clean = 3, bypass = true)); assertEquals(null, off.lowThresholdDb)
    }

    @Test fun loudness_ofFlat6dBShelfEverywhere() = assertEquals(0.0, Loudness.gainDb(emptyList()), 0.0)

    @Test fun spectrum_putsToneInItsBand() {
        val fft = ByteArray(1024); val k = (1000.0 / (48000.0 / 1024)).toInt(); fft[2 * k] = 120
        val l = SpectrumMath(24).levels(fft, 48000.0)
        val hot = l.indices.maxByOrNull { l[it] }!!
        assertTrue("banda $hot", hot in 11..14); assertTrue(l[hot] > 0.8f); assertTrue(l[2] < 0.1f)
    }

    @Test fun spectrum_loudMaster_keepsContrast_andSilenceIsDark() {
        val m = SpectrumMath(24)
        val r = java.util.Random(2)
        // Ruido con caída de 5 dB por octava a tope de escala: no debe quedar todo encendido.
        val fft = ByteArray(1024)
        for (k in 1 until 512) { val a = (127 * Math.pow(k.toDouble(), -0.83)); fft[2 * k] = (a * (0.7 + 0.3 * r.nextDouble())).toInt().toByte() }
        val l = m.levels(fft, 48000.0)
        assertTrue(l.max() > 0.95f); assertTrue("min ${l.min()}", l.min() < 0.4f)
        assertTrue(SpectrumMath(24).levels(ByteArray(1024), 48000.0).all { it == 0f })
    }
}
