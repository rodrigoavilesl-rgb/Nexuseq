package cl.nexus.eq.system

import cl.nexus.eq.dsp.EqMath
import cl.nexus.eq.dsp.FilterSpec
import cl.nexus.eq.dsp.FilterType
import cl.nexus.eq.presets.Presets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Réplica del motor de Android (AOSP, DPFrequency.cpp): cada banda es un escalón sobre bins de FFT,
 * con ventana raíz de Hann y 50 % de solape. Sirve para medir lo que de verdad suena.
 */
private class AospEngine(edges: DoubleArray, gains: DoubleArray, private val n: Int, private val fs: Double) {
    private val h: DoubleArray

    init {
        val g = DoubleArray(n / 2 + 1) { 1.0 }
        var s = 0
        for (b in edges.indices) {
            val stop = (0.5 + edges[b].toFloat() * n / fs).toInt()
            for (k in s..stop) if (k < g.size) g[k] = 10.0.pow(gains[b] / 20)
            s = stop + 1
        }
        val imp = DoubleArray(n) { t -> var a = g[0] + g[n / 2] * (if (t % 2 == 0) 1 else -1); for (k in 1 until n / 2) a += 2 * g[k] * COS[((k.toLong() * t * (MAX / n)) % MAX).toInt()]; a / n }
        val w = DoubleArray(n) { sqrt(0.5 - 0.5 * cos(2 * PI * it / n)) }
        val acf = DoubleArray(n) { l -> var a = 0.0; for (i in 0 until n - l) a += w[i] * w[i + l]; a }
        h = DoubleArray(n) { imp[it] * acf[it] / acf[0] }
    }

    /** Respuesta simétrica: suma de retardos positivos y negativos. */
    fun db(f: Double): Double {
        var re = h[0]
        for (t in 1 until n) re += 2 * h[t] * cos(2 * PI * f * t / fs)
        return 20 * log10(abs(re).coerceAtLeast(1e-9))
    }

    companion object { const val MAX = 4096; val COS = DoubleArray(MAX) { cos(2 * PI * it / MAX) } }
}

class BandMapperTest {
    private val freqs = EqMath.logGrid(40, 28.0, 17000.0)

    private fun worst(id: String, edges: DoubleArray, gains: DoubleArray, block: Int): Double {
        val e = AospEngine(edges, gains, block, 48000.0)
        val want = EqMath.responseDb(Presets.byId(id)!!.filters, 48000.0, freqs)
        return freqs.indices.maxOf { abs(e.db(freqs[it]) - want[it]) }
    }

    @Test fun everyTier_hasAscendingEdges_thatLandOnBins() {
        for (n in BandMapper.TIERS) {
            val m = BandMapper(n)
            assertTrue("$n → ${m.edges.size}", m.edges.size in (n - 3)..n)
            for (i in 1 until m.edges.size) assertTrue(m.edges[i] > m.edges[i - 1])
            for (e in m.edges) assertEquals(0.0, (e / (48000.0 / 4096)) % 1.0, 1e-9)
        }
    }

    @Test fun flat_isExactlyFlat() = assertTrue(BandMapper(96).gainsDb(emptyList()).all { it == 0.0 })

    @Test fun invalidFilterIsSkipped() =
        assertTrue(BandMapper(96).gainsDb(listOf(FilterSpec(FilterType.PEAKING, 90000.0, 6.0, 1.0))).all { it == 0.0 })

    @Test fun audibleResponse_matchesDesign_within03dB() {
        val m = BandMapper(96)
        for (id in listOf("bass_boost", "bass_extremo", "death_metal", "metal", "rock", "hiphop", "ruta", "harman_over_ear", "loudness")) {
            val w = worst(id, m.edges, m.gainsDb(Presets.byId(id)!!.filters), 4096)
            assertTrue("$id error $w dB", w < 0.3)
        }
    }

    /** El método de v2.5 (31 bandas, bloque de 512) sobre el mismo motor: deja registrada la causa del rediseño. */
    @Test fun oldMapping_missedTheBass_byMoreThan2dB() {
        val c = EqMath.logGrid(31, 31.0, 16000.0)
        val edges = DoubleArray(31) { if (it == 30) 20000.0 else sqrt(c[it] * c[it + 1]) }
        val w = worst("bass_boost", edges, EqMath.responseDb(Presets.byId("bass_boost")!!.filters, 48000.0, c), 512)
        assertTrue("error viejo $w", w > 2.0)
    }
}
