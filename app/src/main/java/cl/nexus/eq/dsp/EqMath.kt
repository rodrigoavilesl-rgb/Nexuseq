package cl.nexus.eq.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Matemática de filtros (RBJ cookbook) y respuesta en frecuencia. */
object EqMath {
    const val DEFAULT_FS = 48000.0
    val TEN_BANDS = doubleArrayOf(31.0, 62.0, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0)

    fun coeffs(spec: FilterSpec, fs: Double): BiquadCoeffs {
        require(spec.freq > 0.0 && spec.freq < fs / 2) { "frecuencia fuera de rango: ${spec.freq} Hz" }
        require(spec.q > 0.0) { "Q inválido: ${spec.q}" }
        val a = 10.0.pow(spec.gainDb / 40.0)
        val w0 = 2.0 * PI * spec.freq / fs
        val cw = cos(w0)
        val sw = sin(w0)
        val alpha = sw / (2.0 * spec.q)
        val sa = sqrt(a)
        val b0: Double; val b1: Double; val b2: Double
        val a0: Double; val a1: Double; val a2: Double
        when (spec.type) {
            FilterType.PEAKING -> {
                b0 = 1 + alpha * a; b1 = -2 * cw; b2 = 1 - alpha * a
                a0 = 1 + alpha / a; a1 = -2 * cw; a2 = 1 - alpha / a
            }
            FilterType.LOWSHELF -> {
                b0 = a * ((a + 1) - (a - 1) * cw + 2 * sa * alpha)
                b1 = 2 * a * ((a - 1) - (a + 1) * cw)
                b2 = a * ((a + 1) - (a - 1) * cw - 2 * sa * alpha)
                a0 = (a + 1) + (a - 1) * cw + 2 * sa * alpha
                a1 = -2 * ((a - 1) + (a + 1) * cw)
                a2 = (a + 1) + (a - 1) * cw - 2 * sa * alpha
            }
            FilterType.HIGHSHELF -> {
                b0 = a * ((a + 1) + (a - 1) * cw + 2 * sa * alpha)
                b1 = -2 * a * ((a - 1) + (a + 1) * cw)
                b2 = a * ((a + 1) + (a - 1) * cw - 2 * sa * alpha)
                a0 = (a + 1) - (a - 1) * cw + 2 * sa * alpha
                a1 = 2 * ((a - 1) - (a + 1) * cw)
                a2 = (a + 1) - (a - 1) * cw - 2 * sa * alpha
            }
            FilterType.LOWPASS -> {
                b0 = (1 - cw) / 2; b1 = 1 - cw; b2 = (1 - cw) / 2
                a0 = 1 + alpha; a1 = -2 * cw; a2 = 1 - alpha
            }
            FilterType.HIGHPASS -> {
                b0 = (1 + cw) / 2; b1 = -(1 + cw); b2 = (1 + cw) / 2
                a0 = 1 + alpha; a1 = -2 * cw; a2 = 1 - alpha
            }
        }
        return BiquadCoeffs(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
    }

    fun magnitudeDb(c: BiquadCoeffs, f: Double, fs: Double): Double {
        val w = 2.0 * PI * f / fs
        val c1 = cos(w); val s1 = sin(w)
        val c2 = cos(2 * w); val s2 = sin(2 * w)
        val nr = c.b0 + c.b1 * c1 + c.b2 * c2
        val ni = -(c.b1 * s1 + c.b2 * s2)
        val dr = 1 + c.a1 * c1 + c.a2 * c2
        val di = -(c.a1 * s1 + c.a2 * s2)
        return 20 * log10(hypot(nr, ni) / hypot(dr, di))
    }

    fun logGrid(n: Int = 256, lo: Double = 20.0, hi: Double = 20000.0): DoubleArray {
        val r = ln(hi / lo)
        return DoubleArray(n) { i -> exp(i * r / (n - 1)) * lo }
    }

    /** Respuesta total (dB) de la cadena de filtros en cada frecuencia de [freqs]. */
    fun responseDb(filters: List<FilterSpec>, fs: Double, freqs: DoubleArray = logGrid()): DoubleArray {
        val cs = filters.map { coeffs(it, fs) }
        return DoubleArray(freqs.size) { i -> cs.sumOf { magnitudeDb(it, freqs[i], fs) } }
    }

    /** Preamp (≤ 0) que evita saturar: menos el pico de la respuesta. */
    fun autoPreampDb(filters: List<FilterSpec>, fs: Double = DEFAULT_FS): Double {
        var peak = 0.0
        for (v in responseDb(filters, fs)) if (v > peak) peak = v
        return -peak
    }

    fun bandsToFilters(gains: DoubleArray, q: Double = 1.41): List<FilterSpec> =
        TEN_BANDS.mapIndexed { i, f -> FilterSpec(FilterType.PEAKING, f, gains.getOrElse(i) { 0.0 }, q) }
}
