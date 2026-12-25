package cl.nexus.eq.system

import android.media.audiofx.Visualizer
import cl.nexus.eq.presets.Presets
import kotlinx.coroutines.delay
import kotlin.math.log10

/**
 * Comprueba que el ecualizador llega de verdad a la salida, no solo que Android aceptó la orden.
 * Alterna el sonido normal con uno tipo radio (400 Hz–6 kHz) y mide la mezcla final del teléfono (sesión 0),
 * que está después de los efectos de cada app.
 */
object EngineCheck {
    enum class Verdict { WORKS, IGNORED, UNKNOWN }
    /** [dropDb]: cuánto bajaron los graves respecto de los medios en modo radio. */
    data class Result(val verdict: Verdict, val dropDb: Double, val detail: String = "")

    const val PHASE_MS = 2400L
    private val radio = Presets.byId("mezcla_translation")!!.filters

    /** Graves (60–220 Hz) y medios (700–3000 Hz) de una FFT de Visualizer, en energía. */
    fun split(fft: ByteArray, rateHz: Double): Pair<Double, Double> {
        val hz = rateHz / fft.size
        fun sum(a: Double, b: Double): Double {
            var s = 0.0
            for (k in maxOf(1, (a / hz).toInt())..(b / hz).toInt()) { val r = fft[2 * k].toDouble(); val i = fft[2 * k + 1].toDouble(); s += r * r + i * i }
            return s
        }
        return sum(60.0, 220.0) to sum(700.0, 3000.0)
    }

    fun judge(normal: Pair<Double, Double>, thin: Pair<Double, Double>): Result {
        // Con pocos graves o casi en silencio no hay con qué comparar.
        if (normal.first < 2000 || normal.second < 2000 || thin.second < 500) return Result(Verdict.UNKNOWN, 0.0)
        val drop = 10 * log10((normal.first / normal.second) / ((thin.first + 1) / thin.second))
        return Result(if (drop >= 6) Verdict.WORKS else Verdict.IGNORED, drop)
    }

    suspend fun run(onPhase: (Boolean) -> Unit): Result {
        val sums = Array(2) { DoubleArray(2) }
        val frames = IntArray(2)
        var why = ""
        var slot = -1
        val viz = runCatching {
            Visualizer(0).apply {
                captureSize = Visualizer.getCaptureSizeRange()[1].coerceAtMost(1024)
                scalingMode = Visualizer.SCALING_MODE_NORMALIZED // aunque el volumen esté bajo; solo importa la proporción
                setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                    override fun onWaveFormDataCapture(v: Visualizer?, w: ByteArray?, r: Int) = Unit
                    override fun onFftDataCapture(v: Visualizer?, fft: ByteArray?, r: Int) {
                        val s = slot
                        if (fft != null && s >= 0) { val (l, m) = split(fft, r / 1000.0); sums[s][0] += l; sums[s][1] += m; frames[s]++ }
                    }
                }, Visualizer.getMaxCaptureRate(), false, true)
                enabled = true
            }
        }.onFailure { why = "${it.javaClass.simpleName} ${it.message}" }.getOrNull()
        try {
            repeat(3) {
                for (thin in listOf(false, true)) {
                    slot = -1
                    SoundRepo.probe(if (thin) radio else null)
                    onPhase(thin)
                    delay(600) // deja pasar el cambio y el bloque del motor
                    slot = if (thin) 1 else 0
                    delay(PHASE_MS - 600)
                }
            }
        } finally {
            slot = -1
            SoundRepo.probe(null)
            runCatching { viz?.enabled = false }; runCatching { viz?.release() }
        }
        if (viz == null) return Result(Verdict.UNKNOWN, 0.0, "sin medidor: $why")
        return judge(sums[0][0] to sums[0][1], sums[1][0] to sums[1][1]).copy(detail = "cuadros=${frames.toList()} energía=${sums.map { it.map { v -> v.toLong() } }}")
    }
}
