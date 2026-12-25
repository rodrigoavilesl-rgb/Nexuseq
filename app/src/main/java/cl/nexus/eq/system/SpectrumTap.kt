package cl.nexus.eq.system

import android.media.audiofx.Visualizer
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max

/** Convierte la FFT de Visualizer (bytes real/imag) en [bands] niveles 0..1 repartidos por octavas. */
object SpectrumMath {
    fun levels(fft: ByteArray, rateHz: Double, bands: Int, out: FloatArray = FloatArray(bands)): FloatArray {
        val n = fft.size
        val hz = rateHz / n
        val lo = 45.0; val hi = 15000.0
        for (b in 0 until bands) {
            val f0 = lo * exp(ln(hi / lo) * b / bands); val f1 = lo * exp(ln(hi / lo) * (b + 1) / bands)
            val k0 = max(1, (f0 / hz).toInt()); val k1 = max(k0 + 1, (f1 / hz).toInt()).coerceAtMost(n / 2)
            var m = 0.0
            for (k in k0 until k1) m = max(m, hypot(fft[2 * k].toDouble(), fft[2 * k + 1].toDouble()))
            // La música cae ~4 dB por octava: se compensa para que los agudos también se vean.
            val db = 20 * log10(max(m, 0.5) / 128) + 4.0 * b * ln(hi / lo) / ln(2.0) / bands
            out[b] = ((db + 46) / 48).coerceIn(0.0, 1.0).toFloat()
        }
        return out
    }
}

/** Espectro real de la sesión que está sonando. Requiere el permiso de micrófono, aunque no usa el micrófono. */
class SpectrumTap(private val bands: Int) {
    @Volatile var levels = FloatArray(bands); private set
    @Volatile var live = false; private set
    private var viz: Visualizer? = null
    private var session = 0

    fun follow(id: Int) {
        if (id == session && viz != null) return
        release()
        if (id <= 0) return
        session = id
        viz = runCatching {
            Visualizer(id).apply {
                captureSize = Visualizer.getCaptureSizeRange()[1].coerceAtMost(1024)
                setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                    override fun onWaveFormDataCapture(v: Visualizer?, w: ByteArray?, r: Int) = Unit
                    override fun onFftDataCapture(v: Visualizer?, fft: ByteArray?, r: Int) {
                        if (fft != null) { levels = SpectrumMath.levels(fft, r / 1000.0, bands); live = levels.any { it > 0.02f } }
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
