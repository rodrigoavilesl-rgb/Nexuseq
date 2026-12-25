package cl.nexus.eq.system

import android.media.audiofx.Visualizer
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max

/**
 * Convierte la FFT de Visualizer (bytes real/imag) en niveles 0..1 repartidos por octavas.
 * La referencia sigue al pico reciente de la canción: así un máster muy fuerte no deja todo encendido
 * y uno suave igual se ve. Bajo [FLOOR_DB] se considera silencio.
 */
class SpectrumMath(private val bands: Int) {
    private var ref = FLOOR_DB
    private val db = DoubleArray(bands)

    fun levels(fft: ByteArray, rateHz: Double): FloatArray {
        val n = fft.size
        val hz = rateHz / n
        val lo = 45.0; val span = ln(15000.0 / lo)
        for (b in 0 until bands) {
            val k0 = max(1, (lo * exp(span * b / bands) / hz).toInt())
            val k1 = max(k0 + 1, (lo * exp(span * (b + 1) / bands) / hz).toInt()).coerceAtMost(n / 2)
            var m = 0.0
            for (k in k0 until k1) m = max(m, hypot(fft[2 * k].toDouble(), fft[2 * k + 1].toDouble()))
            // La música cae hacia los agudos: se compensan 3 dB por octava para que también se vean.
            db[b] = if (m < 1.5) -99.0 else 20 * log10(m / 128) + 3.0 * b * span / ln(2.0) / bands
        }
        ref = max(db.max(), max(ref - 0.25, FLOOR_DB))
        return FloatArray(bands) { ((db[it] - ref + RANGE_DB) / RANGE_DB).coerceIn(0.0, 1.0).let { v -> v * v }.toFloat() }
    }

    companion object { const val FLOOR_DB = -18.0; const val RANGE_DB = 34.0 }
}

/** Espectro real de la sesión que está sonando. Requiere el permiso de micrófono, aunque no usa el micrófono. */
class SpectrumTap(private val bands: Int) {
    @Volatile var levels = FloatArray(bands); private set
    @Volatile var live = false; private set
    private var viz: Visualizer? = null
    private var session = 0
    private var math = SpectrumMath(bands)

    fun follow(id: Int) {
        if (id == session && viz != null) return
        release()
        if (id <= 0) return
        session = id
        math = SpectrumMath(bands)
        viz = runCatching {
            Visualizer(id).apply {
                captureSize = Visualizer.getCaptureSizeRange()[1].coerceAtMost(1024)
                setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                    override fun onWaveFormDataCapture(v: Visualizer?, w: ByteArray?, r: Int) = Unit
                    override fun onFftDataCapture(v: Visualizer?, fft: ByteArray?, r: Int) {
                        if (fft != null) { levels = math.levels(fft, r / 1000.0); live = levels.any { it > 0.02f } }
                    }
                }, Visualizer.getMaxCaptureRate(), false, true)
                enabled = true
            }
        }.getOrNull()
    }

    fun release() {
        runCatching { viz?.enabled = false; viz?.release() }
        viz = null; session = 0; live = false; levels = FloatArray(bands)
    }
}
