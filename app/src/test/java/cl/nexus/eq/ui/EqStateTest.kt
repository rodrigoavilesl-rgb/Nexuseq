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

class ToneTest {
    private fun resp(f: List<cl.nexus.eq.dsp.FilterSpec>, hz: Double) = cl.nexus.eq.dsp.EqMath.responseDb(f, 48000.0, doubleArrayOf(hz))[0]

    @Test fun flatTone_addsNoFilters() = assertEquals(0, toneFilters(0.0, 0.0, 0.0).size)

    @Test fun onlyMovedControlsCreateFilters() {
        val f = toneFilters(6.0, 0.0, 0.0)
        assertEquals(1, f.size)
        assertEquals(cl.nexus.eq.dsp.FilterType.LOWSHELF, f[0].type)
        assertEquals(6.0, f[0].gainDb, 0.0)
    }

    @Test fun bass_liftsLowEnd_notHighEnd() {
        val f = toneFilters(6.0, 0.0, 0.0)
        assertEquals(6.0, resp(f, 40.0), 1.0)
        assertEquals(0.0, resp(f, 8000.0), 0.5)
    }

    @Test fun mid_liftsCenter_notExtremes() {
        val f = toneFilters(0.0, 6.0, 0.0)
        assertEquals(6.0, resp(f, 1500.0), 0.5)
        assertEquals(0.0, resp(f, 40.0), 1.0)
        assertEquals(0.0, resp(f, 16000.0), 1.0)
    }

    @Test fun treble_liftsHighEnd_notLowEnd() {
        val f = toneFilters(0.0, 0.0, -6.0)
        assertEquals(-6.0, resp(f, 14000.0), 1.0)
        assertEquals(0.0, resp(f, 100.0), 0.5)
    }

    @Test fun chainOrder_isBase_thenTone_thenBands() {
        val base = listOf(cl.nexus.eq.dsp.FilterSpec(cl.nexus.eq.dsp.FilterType.PEAKING, 200.0, 1.0, 1.0))
        val tone = toneFilters(3.0, 0.0, 0.0)
        val bands = DoubleArray(10).also { it[5] = 2.0 }
        val c = buildChain(base, bands, 20, tone)
        assertEquals(3, c.size)
        assertEquals(base[0], c[0])
        assertEquals(tone[0], c[1])
        assertEquals(1000.0, c[2].freq, 0.0)
    }

    @Test fun toneSurvivesTruncation_beforeBands() {
        val base = List(18) { cl.nexus.eq.dsp.FilterSpec(cl.nexus.eq.dsp.FilterType.PEAKING, 100.0 + it, 1.0, 1.0) }
        val c = buildChain(base, DoubleArray(10) { 1.0 }, 20, toneFilters(3.0, 3.0, 0.0))
        assertEquals(20, c.size)
        assertEquals(toneFilters(3.0, 3.0, 0.0), c.subList(18, 20))
    }
}

class EqSettingsTest {
    @Test fun roundTrip_keepsEverything() {
        val s = EqSettings(
            "death_metal", "Death metal", cl.nexus.eq.presets.Presets.byId("death_metal")!!.filters, List(10) { it - 4.5 }, 2.0, -1.0, 0.5, 3.0, false, -4.0, 40, 20,
            cl.nexus.eq.system.Dynamics.DENSA, true, cl.nexus.eq.dsp.DacConfig(4, cl.nexus.eq.dsp.DacFilter.MINIMA, 0.3, 0.5, 1.2), 150,
        )
        assertEquals(s, EqSettings.fromJson(s.toJson()))
    }

    @Test fun corruptOrMissing_fallsBackToDefaults() {
        for (t in listOf(null, "", "{no", "[]", "{}")) assertEquals(EqSettings(), EqSettings.fromJson(t))
    }

    @Test fun outOfRange_isClamped() {
        val s = EqSettings.fromJson("""{"bass":99,"amp":80,"space":900,"dynamics":"X","width":9}""")
        assertEquals(12.0, s.bass, 0.0); assertEquals(12.0, s.amp, 0.0); assertEquals(100, s.space)
        assertEquals(cl.nexus.eq.system.Dynamics.PURA, s.dynamics); assertEquals(2.0, s.dac.width, 0.0)
    }

    @Test fun strength_scalesPreset_butNotUserBands_andNeverClips() {
        for (p in cl.nexus.eq.presets.Presets.all) {
            val s = EqSettings(base = p.filters, bands = List(10) { if (it == 5) 2.0 else 0.0 }, strength = 200)
            assertEquals(p.id, 2.0, s.chain().last().gainDb, 0.0)
            val plan = cl.nexus.eq.system.SoundEngine.plan(s.sound())
            org.junit.Assert.assertTrue(p.id, cl.nexus.eq.dsp.EqMath.responseDb(plan.filters, 48000.0).max() + plan.inputGainDb <= 0.05)
        }
    }

    @Test fun engineCheck_judgesFairly() {
        val c = cl.nexus.eq.system.EngineCheck
        assertEquals(cl.nexus.eq.system.EngineCheck.Verdict.WORKS, c.judge(1e6 to 5e5, 1e4 to 4e5).verdict)
        assertEquals(cl.nexus.eq.system.EngineCheck.Verdict.IGNORED, c.judge(1e6 to 5e5, 9e5 to 4.6e5).verdict)
        assertEquals(cl.nexus.eq.system.EngineCheck.Verdict.UNKNOWN, c.judge(100.0 to 5e5, 90.0 to 5e5).verdict)
    }
}
