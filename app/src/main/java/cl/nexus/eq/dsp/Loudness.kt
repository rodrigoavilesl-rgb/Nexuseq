package cl.nexus.eq.dsp

import kotlin.math.log10
import kotlin.math.pow

/**
 * Cuánto cambia el volumen percibido una curva, medido sobre ruido rosa con ponderación K (ITU-R BS.1770).
 * Sirve para comparar «original» y «procesado» al mismo volumen: más fuerte casi siempre parece mejor.
 */
object Loudness {
    private val grid = EqMath.logGrid(200, 25.0, 18000.0)
    private val shelf = BiquadCoeffs(1.53512485958697, -2.69169618940638, 1.19839281085285, -1.69065929318241, 0.73248077421585)
    private val highpass = BiquadCoeffs(1.0, -2.0, 1.0, -1.99004745483398, 0.99007225036621)
    private val weights = DoubleArray(grid.size) {
        10.0.pow((EqMath.magnitudeDb(shelf, grid[it], 48000.0) + EqMath.magnitudeDb(highpass, grid[it], 48000.0)) / 10.0)
    }
    private val total = weights.sum()

    fun gainDb(filters: List<FilterSpec>): Double {
        if (filters.isEmpty()) return 0.0
        val r = EqMath.responseDb(filters, EqMath.DEFAULT_FS, grid)
        var s = 0.0
        for (i in r.indices) s += weights[i] * 10.0.pow(r[i] / 10.0)
        return 10.0 * log10(s / total)
    }
}
