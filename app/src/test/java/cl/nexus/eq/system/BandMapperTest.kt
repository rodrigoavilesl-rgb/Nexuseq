package cl.nexus.eq.system

import cl.nexus.eq.dsp.EqMath
import cl.nexus.eq.dsp.FilterSpec
import cl.nexus.eq.dsp.FilterType
import cl.nexus.eq.presets.Presets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class BandMapperTest {
    @Test fun thirtyOneCenters_increasing_from31to16000() {
        val c = BandMapper.CENTERS
        assertEquals(31, c.size)
        assertEquals(31.0, c.first(), 1.0)
        assertEquals(16000.0, c.last(), 1.0)
        for (i in 1 until c.size) assertTrue(c[i] > c[i - 1])
    }

    @Test fun edges_areUpperBounds_betweenCenters_lastIs20kHz() {
        val e = BandMapper.EDGES
        assertEquals(31, e.size)
        assertEquals(20000.0, e.last(), 0.0)
        for (i in 0 until 30) assertTrue(e[i] > BandMapper.CENTERS[i] && e[i] < BandMapper.CENTERS[i + 1])
    }

    @Test fun emptyChain_isFlat() {
        assertTrue(BandMapper.gainsDb(emptyList()).all { it == 0.0 })
    }

    @Test fun peakingPlus6At1kHz_showsInNearestBand_notAt31Hz() {
        val g = BandMapper.gainsDb(listOf(FilterSpec(FilterType.PEAKING, 1000.0, 6.0, 1.41)))
        val i = BandMapper.CENTERS.indices.minBy { abs(BandMapper.CENTERS[it] - 1000.0) }
        assertEquals(6.0, g[i], 0.7)
        assertTrue(abs(g[0]) < 0.5)
    }

    @Test fun presetFilters_reachTheBands_regressionForSystemModeBug() {
        val g = BandMapper.gainsDb(Presets.byId("bass_boost")!!.filters)
        assertTrue("max low band=${g.take(6).max()}", g.take(6).max() >= 4.0)
    }

    @Test fun mapping_followsExactResponseWithin1dB_forEveryPreset() {
        for (p in Presets.all) {
            val g = BandMapper.gainsDb(p.filters)
            val exact = EqMath.responseDb(p.filters, 48000.0, BandMapper.CENTERS)
            for (i in g.indices) assertEquals("${p.id} band $i", exact[i], g[i], 1e-9)
        }
    }

    @Test fun invalidFilterIsSkipped() {
        val g = BandMapper.gainsDb(listOf(FilterSpec(FilterType.PEAKING, 90000.0, 6.0, 1.0)))
        assertTrue(g.all { it == 0.0 })
    }
}
