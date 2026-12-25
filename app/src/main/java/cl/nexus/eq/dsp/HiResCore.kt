package cl.nexus.eq.dsp

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Filtro de reconstrucción, como los que traen los DAC de hardware. */
enum class DacFilter(val label: String, val hint: String) {
    LINEAL("Lineal", "Corte firme en 20 kHz, fase intacta"),
    SUAVE("Suave", "Caída lenta desde 15 kHz, transitorios más limpios"),
    MINIMA("Fase mínima", "Sin pre-eco: el golpe llega antes que la cola"),
}

data class DacConfig(
    val oversample: Int = 2,
    val filter: DacFilter = DacFilter.LINEAL,
    /** 0..1: armónicos de 2.º y 3.er orden, tipo válvula. */
    val tube: Double = 0.0,
    /** 0..1: mezcla cruzada para audífonos. */
    val crossfeed: Double = 0.0,
    /** 0..2: 1 = ancho original. */
    val width: Double = 1.0,
)

/** Diseño de los FIR de reconstrucción. */
object DacFir {
    private fun bessel(x: Double): Double {
        var s = 1.0; var t = 1.0; var k = 1
        while (t > 1e-14 * s) { t *= (x / (2 * k)) * (x / (2 * k)); s += t; k++ }
        return s
    }

    /** Pasa-bajos Kaiser de ganancia [l] (compensa los ceros insertados). [fc] relativo a fs de salida. */
    private fun kaiser(taps: Int, fc: Double, beta: Double, l: Int): DoubleArray {
        val m = (taps - 1) / 2.0
        val h = DoubleArray(taps) { n ->
            val x = n - m
            val sinc = if (abs(x) < 1e-9) 2 * fc else sin(2 * PI * fc * x) / (PI * x)
            sinc * bessel(beta * sqrt(max(0.0, 1 - (x / m) * (x / m)))) / bessel(beta)
        }
        val g = l / h.sum()
        for (i in h.indices) h[i] *= g
        return h
    }

    fun design(filter: DacFilter, l: Int): DoubleArray = when (filter) {
        DacFilter.LINEAL -> kaiser(80 * l, 0.5 / l, 9.6, l)
        DacFilter.SUAVE -> kaiser(24 * l, 0.44 / l, 7.0, l)
        DacFilter.MINIMA -> minimumPhase(kaiser(80 * l, 0.5 / l, 9.6, l))
    }

    /** Fase mínima por cepstrum real plegado. */
    internal fun minimumPhase(h: DoubleArray): DoubleArray {
        var n = 1
        while (n < h.size * 16) n = n shl 1
        val re = DoubleArray(n); val im = DoubleArray(n)
        h.copyInto(re)
        fft(re, im, false)
        for (i in 0 until n) { re[i] = ln(max(sqrt(re[i] * re[i] + im[i] * im[i]), 1e-7)); im[i] = 0.0 }
        fft(re, im, true)
        for (i in 1 until n / 2) { re[i] *= 2.0 }
        for (i in n / 2 + 1 until n) re[i] = 0.0
        im.fill(0.0)
        fft(re, im, false)
        for (i in 0 until n) { val a = exp(re[i]); val p = im[i]; re[i] = a * cos(p); im[i] = a * sin(p) }
        fft(re, im, true)
        return re.copyOf(h.size)
    }

    internal fun fft(re: DoubleArray, im: DoubleArray, inverse: Boolean) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j or bit
            if (i < j) { val a = re[i]; re[i] = re[j]; re[j] = a; val b = im[i]; im[i] = im[j]; im[j] = b }
        }
        var len = 2
        while (len <= n) {
            val ang = 2 * PI / len * if (inverse) 1 else -1
            val half = len / 2
            for (k in 0 until half) {
                val wr = cos(ang * k); val wi = sin(ang * k)
                var i = k
                while (i < n) {
                    val q = i + half
                    val tr = re[q] * wr - im[q] * wi
                    val ti = re[q] * wi + im[q] * wr
                    re[q] = re[i] - tr; im[q] = im[i] - ti
                    re[i] += tr; im[i] += ti
                    i += len
                }
            }
            len = len shl 1
        }
        if (inverse) for (i in 0 until n) { re[i] /= n; im[i] /= n }
    }
}

/**
 * Limitador con anticipación. Garantiza el techo: la ganancia aplicada a cada muestra es el promedio de
 * mínimos que ya la incluyen, así que nunca queda por encima de lo que esa muestra necesita.
 */
class LookaheadLimiter(ceilingDb: Double, fs: Double, private val channels: Int, lookMs: Double = 1.5, releaseMs: Double = 90.0) {
    private val ceil = 10.0.pow(ceilingDb / 20)
    private val w = max(2, (fs * lookMs / 1000).toInt())
    private val rel = 1 - exp(-1.0 / (releaseMs / 1000 * fs))
    private val delay = DoubleArray(w * channels)
    private val gains = DoubleArray(w) { 1.0 }
    private var gainSum = w.toDouble()
    private val dqV = DoubleArray(w + 1); private val dqT = LongArray(w + 1)
    private var head = 0; private var size = 0
    private var t = 0L
    private var g = 1.0
    var reductionDb = 0.0; private set

    fun process(frame: DoubleArray) {
        var p = 0.0
        for (c in 0 until channels) p = max(p, abs(frame[c]))
        val need = if (p > ceil) ceil / p else 1.0
        while (size > 0 && dqV[(head + size - 1) % dqV.size] >= need) size--
        dqV[(head + size) % dqV.size] = need; dqT[(head + size) % dqV.size] = t; size++
        while (dqT[head] <= t - w) { head = (head + 1) % dqV.size; size-- }
        val m = dqV[head]
        g = if (m < g) m else g + (m - g) * rel
        val i = (t % w).toInt()
        gainSum += g - gains[i]; gains[i] = g
        if (i == 0) gainSum = gains.sum() // evita deriva numérica
        val o = ((t + 1) % w).toInt()
        val k = min(1.0, gainSum / w)
        for (c in 0 until channels) {
            delay[i * channels + c] = frame[c]
            frame[c] = delay[o * channels + c] * k
        }
        reductionDb = -20 * kotlin.math.log10(max(k, 1e-6))
        t++
    }
}

/**
 * Cadena Hi-Res para archivos propios, en doble precisión:
 * preamp → EQ → escena (ancho + mezcla cruzada) → sobremuestreo → válvula → limitador de pico real.
 * El limitador trabaja ya sobremuestreado, por eso atrapa picos entre muestras que un limitador normal no ve.
 */
class HiResCore(val fs: Double, val channels: Int, val config: DacConfig) {
    /** Nunca se pide más de 192 kHz, el máximo de AudioTrack. */
    val factor: Int = effectiveFactor(fs.toInt(), config.oversample)
    val outRate: Int = fs.toInt() * factor

    private var biquads: Array<Array<Biquad>> = Array(channels) { emptyArray() }
    private var preamp = 1.0
    private val x = DoubleArray(channels)
    private val out = DoubleArray(channels)

    private val fir = if (factor > 1) DacFir.design(config.filter, factor) else doubleArrayOf(1.0)
    private val phaseLen = (fir.size + factor - 1) / factor
    private val phases = Array(factor) { p -> DoubleArray(phaseLen) { k -> fir.getOrElse(k * factor + p) { 0.0 } } }
    private val hist = Array(channels) { DoubleArray(phaseLen * 2) }
    private var hp = 0

    private val lpA = 1 - exp(-2 * PI * 700.0 / fs)
    private val lp = DoubleArray(2); private val lpDelayed = DoubleArray(2)
    private val itd = max(1, (fs * 0.0003).toInt())
    private val cfDelay = Array(2) { DoubleArray(itd) }
    private var cp = 0

    private val dcR = 1 - 2 * PI * 5.0 / outRate
    private val dcX = DoubleArray(channels); private val dcY = DoubleArray(channels)
    private val limiter = LookaheadLimiter(-1.0, outRate.toDouble(), channels)
    val reductionDb get() = limiter.reductionDb

    fun setChain(filters: List<FilterSpec>, preampDb: Double) {
        preamp = 10.0.pow(preampDb / 20)
        val cs = filters.mapNotNull { runCatching { EqMath.coeffs(it, fs) }.getOrNull() }
        if (biquads.isNotEmpty() && biquads[0].size == cs.size) {
            // Misma estructura: conserva el estado para que mover un control no haga «clic».
            for (ch in biquads) for (i in cs.indices) ch[i].setCoeffs(cs[i])
        } else biquads = Array(channels) { Array(cs.size) { i -> Biquad(cs[i]) } }
    }

    /** Un cuadro de entrada en [input] desde [offset]; entrega [factor] cuadros a [sink]. */
    fun process(input: DoubleArray, offset: Int, sink: (DoubleArray) -> Unit) {
        for (c in 0 until channels) {
            var v = input[offset + c] * preamp
            for (b in biquads[c]) v = b.process(v)
            x[c] = v
        }
        if (channels == 2) stage()
        if (factor == 1) { x.copyInto(out); finish(sink); return }
        hp = if (hp == 0) phaseLen - 1 else hp - 1
        for (c in 0 until channels) { hist[c][hp] = x[c]; hist[c][hp + phaseLen] = x[c] }
        for (p in 0 until factor) {
            val h = phases[p]
            for (c in 0 until channels) {
                val b = hist[c]; var s = 0.0
                for (k in 0 until phaseLen) s += h[k] * b[hp + k]
                out[c] = s
            }
            finish(sink)
        }
    }

    private fun stage() {
        if (config.width != 1.0) {
            val m = (x[0] + x[1]) / 2; val s = (x[0] - x[1]) / 2 * config.width
            x[0] = m + s; x[1] = m - s
        }
        if (config.crossfeed > 0) {
            val k = 0.42 * config.crossfeed
            for (c in 0..1) {
                lp[c] += (x[c] - lp[c]) * lpA
                lpDelayed[c] = cfDelay[c][cp]; cfDelay[c][cp] = lp[c]
            }
            cp = (cp + 1) % itd
            val l = x[0] + k * (lpDelayed[1] - lp[0]); val r = x[1] + k * (lpDelayed[0] - lp[1])
            x[0] = l; x[1] = r
        }
    }

    private fun finish(sink: (DoubleArray) -> Unit) {
        if (config.tube > 0) {
            val k2 = 0.05 * config.tube; val k3 = 0.02 * config.tube
            for (c in 0 until channels) {
                val v = out[c].coerceIn(-1.5, 1.5)
                val y = out[c] + k2 * v * v - k3 * v * v * v
                val d = y - dcX[c] + dcR * dcY[c] // el 2.º armónico deja continua: se retira
                dcX[c] = y; dcY[c] = d; out[c] = d
            }
        }
        limiter.process(out)
        sink(out)
    }

    companion object {
        fun effectiveFactor(fs: Int, wanted: Int): Int {
            var f = if (wanted >= 4) 4 else if (wanted >= 2) 2 else 1
            while (f > 1 && fs * f > 192000) f /= 2
            return f
        }
    }
}
