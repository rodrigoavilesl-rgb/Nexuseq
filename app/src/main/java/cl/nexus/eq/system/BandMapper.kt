package cl.nexus.eq.system

import cl.nexus.eq.dsp.EqMath
import cl.nexus.eq.dsp.FilterSpec
import kotlin.math.sqrt

/**
 * Convierte la cadena completa (preset + bandas + AutoEQ) en las 31 bandas (≈ 1/3 de octava) de DynamicsProcessing.
 * Cada banda recibe la respuesta de la cadena en su frecuencia central.
 */
object BandMapper {
    const val BANDS = 31

    /** Centros log-espaciados 31 Hz a 16 kHz (≈ 1/3 de octava). */
    val CENTERS: DoubleArray = EqMath.logGrid(BANDS, 31.0, 16000.0)

    /** Límite superior de cada banda (DynamicsProcessing usa el corte como borde superior). */
    val EDGES: DoubleArray = DoubleArray(BANDS) { i ->
        if (i == BANDS - 1) 20000.0 else sqrt(CENTERS[i] * CENTERS[i + 1])
    }

    fun gainsDb(filters: List<FilterSpec>, fs: Double = EqMath.DEFAULT_FS): DoubleArray {
        val valid = filters.filter { runCatching { EqMath.coeffs(it, fs) }.isSuccess }
        return EqMath.responseDb(valid, fs, CENTERS)
    }
}
