package cl.nexus.eq.calib

import cl.nexus.eq.dsp.DacFir
import cl.nexus.eq.dsp.EqMath
import cl.nexus.eq.dsp.FilterSpec
import cl.nexus.eq.dsp.FilterType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Una toma: respuesta relativa por banda (dB) y cuánto sobresale del ruido ambiente. */
class Take(val db: DoubleArray, val snr: DoubleArray)

/** Resultado de promediar tomas. [spreadDb] = cuánto difieren entre sí. */
class CalibResult(val measured: DoubleArray, val filters: List<FilterSpec>, val spreadDb: Double)

/**
 * Calibración con el micrófono del teléfono. Compara la energía por banda del barrido emitido y del grabado, así que no
 * depende del retardo Bluetooth. Un micrófono de teléfono no es plano (Android solo exige ±10 dB), por eso la
 * corrección es deliberadamente tímida: nada bajo 200 Hz, realces de 3 dB como máximo y 60 % de lo medido.
 */
object CalibMath {
    const val FS = 48000
    /** Sextos de octava entre 100 Hz y ~12,9 kHz. */
    val CENTERS = DoubleArray(43) { 100.0 * 2.0.pow(it / 6.0) }
    const val LOW = 200.0
    const val HIGH = 10000.0
    private const val N = 16384
    private const val MIN_SNR = 12.0

    fun sweep(sec: Double, f0: Double = 90.0, f1: Double = 15000.0, amp: Double = 0.25): FloatArray {
        val n = (sec * FS).toInt(); val k = ln(f1 / f0); val fade = FS / 20
        return FloatArray(n) { i ->
            val t = i.toDouble() / FS
            val env = min(1.0, min(i, n - 1 - i).toDouble() / fade)
            (amp * env * sin(2 * PI * f0 * sec / k * (exp(t / sec * k) - 1))).toFloat()
        }
    }

    /** Energía total por banda y número de bloques analizados. */
    private fun energy(x: FloatArray): Pair<DoubleArray, Int> {
        val out = DoubleArray(CENTERS.size); var blocks = 0
        val re = DoubleArray(N); val im = DoubleArray(N); val hz = FS.toDouble() / N; val half = 2.0.pow(1.0 / 12)
        var s = -N / 2
        while (s < x.size) {
            for (i in 0 until N) { re[i] = x.getOrElse(s + i) { 0f } * (0.5 - 0.5 * cos(2 * PI * i / N)); im[i] = 0.0 }
            DacFir.fft(re, im, false)
            for (b in CENTERS.indices) {
                val a = Math.ceil(CENTERS[b] / half / hz).toInt(); val z = (CENTERS[b] * half / hz).toInt()
                for (k in a..z) out[b] += re[k] * re[k] + im[k] * im[k]
            }
            blocks++; s += N / 2
        }
        return out to blocks
    }

    /** [noise]: grabación en silencio; [rec]: grabación mientras suena [played]. */
    fun take(noise: FloatArray, rec: FloatArray, played: FloatArray): Take {
        val (en, bn) = energy(noise); val (er, br) = energy(rec); val (ep, _) = energy(played)
        val snr = DoubleArray(CENTERS.size); val db = DoubleArray(CENTERS.size)
        // Los bloques de borde están medio vacíos: el ruido se escala por duración real.
        val scale = rec.size.toDouble() / noise.size
        for (b in db.indices) {
            val floor = en[b] * scale + 1e-15
            val sig = (er[b] - floor).coerceAtLeast(floor * 1e-3)
            snr[b] = 10 * log10(sig / floor)
            db[b] = 10 * log10(sig / (ep[b] + 1e-15))
        }
        return Take(db, snr)
    }

    /** null si la toma sirve; si no, qué hacer para que sirva. */
    fun problem(t: Take, peak: Float): String? {
        val r = CENTERS.indices.filter { CENTERS[it] in 300.0..8000.0 }
        val ok = r.count { t.snr[it] >= MIN_SNR }
        return when {
            peak > 0.97f -> "El micrófono se saturó. Baja un poco el volumen o aléjate y repite."
            r.count { t.snr[it] >= 3 } < r.size / 3 -> "Casi no se oyó el barrido. Revisa que suene por el parlante y sube el volumen."
            ok < r.size * 0.8 -> "Hay mucho ruido alrededor. Sube el volumen o busca silencio y repite."
            else -> null
        }
    }

    fun solve(takes: List<Take>, strength: Double = 0.6): CalibResult {
        require(takes.isNotEmpty())
        val ref = CENTERS.indices.filter { CENTERS[it] in 300.0..5000.0 }
        // Cada toma se alinea en nivel antes de promediar: el celular pudo quedar más cerca o más lejos.
        val lv = takes.map { t -> val m = ref.sumOf { t.db[it] } / ref.size; DoubleArray(CENTERS.size) { t.db[it] - m } }
        val mean = DoubleArray(CENTERS.size) { b -> lv.sumOf { it[b] } / lv.size }
        val spread = if (lv.size < 2) 0.0 else ref.sumOf { b -> sqrt(lv.sumOf { (it[b] - mean[b]).pow(2) } / (lv.size - 1)) } / ref.size
        val usable = BooleanArray(CENTERS.size) { b -> CENTERS[b] in LOW..HIGH && takes.all { it.snr[b] >= MIN_SNR } }
        // Un tercio de octava: los picos y valles finos son del lugar, no del parlante.
        val smooth = DoubleArray(CENTERS.size) { b -> val r = (b - 1).coerceAtLeast(0)..(b + 1).coerceAtMost(mean.size - 1); r.sumOf { mean[it] } / r.count() }
        val want = DoubleArray(CENTERS.size) { b ->
            if (!usable[b]) 0.0 else {
                val target = -0.5 * ln(CENTERS[b] / 1225.0) / ln(2.0) // leve caída hacia agudos, como suena natural en una pieza
                ((target - smooth[b]) * strength).coerceIn(-6.0, 3.0)
            }
        }
        return CalibResult(smooth, fit(want), spread)
    }

    /** Ajuste voraz: agrega de a un filtro donde más error queda, con el ancho que más lo reduce. */
    fun fit(want: DoubleArray, max: Int = 5): List<FilterSpec> {
        val out = ArrayList<FilterSpec>()
        val res = want.copyOf()
        val area = CENTERS.indices.filter { CENTERS[it] in LOW..HIGH }
        repeat(max) {
            var best: FilterSpec? = null; var gain = 0.0; var bestR: DoubleArray? = null
            for (b in area) {
                if (abs(res[b]) < 0.7) continue
                for (q in doubleArrayOf(0.7, 1.0, 1.5, 2.2)) for (k in doubleArrayOf(0.7, 1.0)) {
                    val f = FilterSpec(FilterType.PEAKING, CENTERS[b], (res[b] * k).coerceIn(-6.0, 3.0), q)
                    val r = EqMath.responseDb(listOf(f), EqMath.DEFAULT_FS, CENTERS)
                    val g = CENTERS.indices.sumOf { res[it] * res[it] - (res[it] - r[it]).pow(2) }
                    if (g > gain) { gain = g; best = f; bestR = r }
                }
            }
            if (best == null || gain < 1.5) return out
            val r = bestR!!
            for (i in res.indices) res[i] -= r[i]
            out.add(best!!)
        }
        return out
    }
}
