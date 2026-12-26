package cl.nexus.eq.presets

import cl.nexus.eq.dsp.EqMath
import cl.nexus.eq.dsp.FilterType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PresetsTest {
    private fun resp(id: String, f: Double, fs: Double = 48000.0) =
        EqMath.responseDb(Presets.byId(id)!!.filters, fs, doubleArrayOf(f))[0]

    @Test fun fiftyNinePresetsWithUniqueIds() {
        assertEquals(59, Presets.all.size)
        assertEquals(59, Presets.all.map { it.id }.toSet().size)
    }

    /** Reglas de diseño declaradas en Presets. */
    @Test fun designRules_hold() {
        val grid = EqMath.logGrid(1024, 20.0, 20000.0)
        for (p in Presets.all.filter { it.category != Presets.CLASICOS }) { // las curvas 2.5 se guardan tal como eran
            val r = EqMath.responseDb(p.filters, 48000.0, grid)
            assertTrue("${p.id} pico ${r.max()}", r.max() <= if (p.id == "bass_extremo") 9.0 else 7.0)
            if (resp(p.id, 50.0) >= 4.0) assertTrue("${p.id} barro ${resp(p.id, 300.0)}", resp(p.id, 300.0) <= 0.5)
            for (i in grid.indices) if (grid[i] in 2500.0..5000.0) assertTrue("${p.id} áspero", r[i] <= 3.0)
        }
    }

    @Test fun allSpotifyNamesAreCovered() {
        val ids = listOf("acustica", "bass_boost", "bass_reducer", "clasica", "dance", "deep", "electronica", "plano", "hiphop", "jazz", "latina",
            "loudness", "lounge", "piano", "pop", "rnb", "rock", "parlante_pequeno", "podcast", "agudos_mas", "agudos_menos", "voces")
        assertEquals(22, ids.size)
        for (i in ids) assertTrue(i, Presets.byId(i)!!.origin.contains("Spotify"))
    }

    @Test fun everyPresetFitsInTwentyFilters_andHasText() {
        for (p in Presets.all) {
            assertTrue(p.id, p.filters.size <= 20)
            assertTrue(p.id, p.name.isNotBlank() && p.description.isNotBlank() && p.category.isNotBlank())
        }
    }

    @Test fun autoPreampNeverNeedsMoreThan12dB_andPreventsClipping() {
        val grid = EqMath.logGrid(2048, 20.0, 20000.0)
        for (p in Presets.all) {
            val pre = EqMath.autoPreampDb(p.filters, 48000.0)
            assertTrue("${p.id} preamp=$pre", pre >= -12.0)
            val peak = EqMath.responseDb(p.filters, 48000.0, grid).max() + pre
            assertTrue("${p.id} peak=$peak", peak <= 0.05)
        }
    }

    @Test fun flatPresetIsEmpty() {
        assertTrue(Presets.byId("plano")!!.filters.isEmpty())
    }

    @Test fun bassBoost_adds6dBAt50Hz() = assertTrue(resp("bass_boost", 50.0) >= 6.0)

    @Test fun bassReducer_cuts4dBAt50Hz() = assertTrue(resp("bass_reducer", 50.0) <= -4.0)

    @Test fun voces_hasSubsonicHighpassUnder100Hz() {
        val hp = Presets.byId("voces")!!.filters.first { it.type == FilterType.HIGHPASS }
        assertTrue(hp.freq <= 100.0)
    }

    @Test fun estudioReferencia_isFlatAbove40Hz_andCutsSubsonic() {
        for (f in listOf(40.0, 100.0, 1000.0, 10000.0, 16000.0)) assertTrue("f=$f", abs(resp("estudio_referencia", f)) < 0.5)
        assertTrue(resp("estudio_referencia", 20.0) <= -3.0)
    }

    @Test fun bbcDip_dipsAt2500Hz_andLeavesBassAlone() {
        assertTrue(resp("bbc_dip", 2500.0) <= -1.5)
        assertTrue(abs(resp("bbc_dip", 200.0)) < 1.0)
    }

    @Test fun harmanTargets_haveBassShelf() {
        for (id in listOf("harman_sala", "harman_over_ear", "harman_in_ear")) assertTrue(id, resp(id, 50.0) >= 3.0)
    }

    @Test fun mezclaTranslation_isBandLimited() {
        assertTrue(resp("mezcla_translation", 60.0) <= -6.0)
        assertTrue(resp("mezcla_translation", 12000.0) <= -6.0)
        assertTrue(resp("mezcla_translation", 1000.0) >= -2.0)
    }

    @Test fun hiresAire_liftsHighEnd() = assertTrue(resp("hires_aire", 14000.0) >= 1.0)

    @Test fun responseIsConsistentBetween48kAnd96k() {
        val freqs = doubleArrayOf(30.0, 100.0, 1000.0, 5000.0, 10000.0, 14000.0)
        for (p in Presets.all) for (f in freqs) {
            // Un pasa-bajos cerca de Nyquist se alabea con la transformada bilineal: se compara solo bajo su corte.
            val lp = p.filters.firstOrNull { it.type == FilterType.LOWPASS }
            if (lp != null && f > lp.freq) continue
            val d = abs(resp(p.id, f, 48000.0) - resp(p.id, f, 96000.0))
            assertTrue("${p.id} f=$f diff=$d", d < 0.5)
        }
    }

    @Test fun byId_unknownIsNull() = assertEquals(null, Presets.byId("no_existe"))

    @Test fun categoriesIncludeEstudioAndHiFi() {
        val cats = Presets.all.map { it.category }.toSet()
        assertNotNull(cats.firstOrNull { it == "Estudio" })
        assertNotNull(cats.firstOrNull { it == "Hi-Fi / Hi-Res" })
    }
}
