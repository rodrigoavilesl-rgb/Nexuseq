package cl.nexus.eq.dsp

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Limitador de picos sin lookahead: ataque instantáneo (la salida nunca supera el techo)
 * y recuperación exponencial. Una sola ganancia para todos los canales (no mueve la imagen).
 */
class PeakLimiter(ceilingDb: Double = -1.0, private val releaseMs: Double = 80.0) {
    private val ceilingLin = 10.0.pow(ceilingDb / 20.0)
    private var releaseCoef = 1.0
    private var gain = 1.0

    /** Pico de salida (0..) desde el último [reset]. */
    @Volatile
    var peak: Double = 0.0
        private set

    fun configure(sampleRate: Double) {
        releaseCoef = 1.0 - exp(-1.0 / (releaseMs / 1000.0 * sampleRate))
    }

    /** Procesa un frame (una muestra por canal) in-place. */
    fun processFrame(samples: DoubleArray) {
        var p = 0.0
        for (s in samples) p = max(p, abs(s))
        val limit = if (p > 1e-12) ceilingLin / p else 1.0
        gain = min(1.0, min(gain + (1.0 - gain) * releaseCoef, limit))
        var out = 0.0
        for (i in samples.indices) {
            samples[i] *= gain
            out = max(out, abs(samples[i]))
        }
        if (out > peak) peak = out
    }

    fun reset() {
        gain = 1.0
        peak = 0.0
    }
}
