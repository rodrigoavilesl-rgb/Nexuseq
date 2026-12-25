package cl.nexus.eq.system

import cl.nexus.eq.dsp.EqMath
import cl.nexus.eq.dsp.FilterSpec
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Traduce la cadena de filtros a las bandas de DynamicsProcessing.
 *
 * El motor de Android trabaja en bloques de FFT y cada banda es un ESCALÓN sobre bins enteros. Con el bloque
 * por defecto (10 ms → 512 muestras) un bin mide 94 Hz: todo lo que está bajo ~140 Hz comparte uno o dos bins y el
 * bajo queda mal ecualizado. Aquí se piden [FRAME_MS] (4096 muestras → 11,7 Hz por bin) y los bordes de banda
 * se alinean a los bins: resolución de un bin en graves y pasos logarítmicos finos hacia arriba.
 */
class BandMapper(val bands: Int, val block: Int = BLOCK, val fs: Double = EqMath.DEFAULT_FS) {
    private val bin = fs / block

    /** Último bin (inclusive) de cada banda. */
    private val stops: IntArray = buildStops()

    /** Frecuencia de corte (borde superior) de cada banda, en Hz. */
    val edges: DoubleArray = DoubleArray(stops.size) { stops[it] * bin }

    private val binFreqs = DoubleArray(stops.last() + 1) { (it * bin).coerceIn(bin / 2, fs * 0.48) }

    fun gainsDb(filters: List<FilterSpec>): DoubleArray {
        val valid = filters.filter { runCatching { EqMath.coeffs(it, fs) }.isSuccess }
        if (valid.isEmpty()) return DoubleArray(stops.size)
        val r = EqMath.responseDb(valid, fs, binFreqs)
        var start = 0
        return DoubleArray(stops.size) { b ->
            var sum = 0.0
            for (k in start..stops[b]) sum += r[k]
            val g = sum / (stops[b] - start + 1)
            start = stops[b] + 1
            g.coerceIn(-MAX_DB, MAX_DB)
        }
    }

    private fun buildStops(): IntArray {
        fun build(ratio: Double): List<Int> {
            val s = mutableListOf(1)
            while (s.last() * bin < TOP_HZ) s.add(max(s.last() + 1, (s.last() * ratio).roundToInt()))
            return s
        }
        var lo = 1.0001
        var hi = 3.0
        repeat(50) { val m = (lo + hi) / 2; if (build(m).size > bands) lo = m else hi = m }
        val s = build(hi).toIntArray()
        s[s.size - 1] = min(block / 2, max(s.last(), block / 2))
        return s
    }

    companion object {
        /** Duración pedida al motor: cae en 4096 muestras tanto a 44,1 como a 48 kHz. */
        const val FRAME_MS = 80f
        const val BLOCK = 4096
        /** De más a menos fino: si el fabricante rechaza uno se prueba el siguiente. */
        val TIERS = intArrayOf(96, 64, 31)
        private const val TOP_HZ = 20000.0
        private const val MAX_DB = 24.0
    }
}
