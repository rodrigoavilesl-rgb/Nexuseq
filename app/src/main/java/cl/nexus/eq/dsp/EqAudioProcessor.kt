package cl.nexus.eq.dsp

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow

/**
 * Cadena DSP de la ruta de archivos: preamp → biquads en cascada → limitador de picos.
 * Acepta PCM 16 bit y float (la salida float del reproductor cubre 24/32 bit Hi-Res).
 */
@UnstableApi
class EqAudioProcessor : BaseAudioProcessor() {
    private class Config(val filters: List<FilterSpec>, val preampLin: Double, val version: Int)

    private val pending = AtomicReference(Config(emptyList(), 1.0, 0))
    private var applied = -1
    private var sampleRate = 48000.0
    private var channels = 2
    private var is16Bit = true
    private var preampLin = 1.0
    private var biquads: Array<Array<Biquad>> = emptyArray()
    private val limiter = PeakLimiter(ceilingDb = -1.0)
    private var frame = DoubleArray(2)

    /** Pico (0..1) del último buffer procesado, para el medidor de la UI. */
    @Volatile
    var peakMeter: Float = 0f
        private set

    /** Formato del audio en curso, p. ej. "96 kHz · float32". */
    @Volatile
    var format: String = "—"
        private set

    /** [preampDb] es la ganancia total (preamp + amplificador). */
    fun setChain(filters: List<FilterSpec>, preampDb: Double) {
        val v = pending.get().version + 1
        pending.set(Config(filters, 10.0.pow(preampDb / 20.0), v))
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        is16Bit = when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT -> true
            C.ENCODING_PCM_FLOAT -> false
            else -> throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        sampleRate = inputAudioFormat.sampleRate.toDouble()
        channels = inputAudioFormat.channelCount
        frame = DoubleArray(channels)
        limiter.configure(sampleRate)
        applied = -1
        val khz = inputAudioFormat.sampleRate / 1000.0
        val khzText = if (khz == khz.toInt().toDouble()) khz.toInt().toString() else khz.toString()
        format = "$khzText kHz · ${if (is16Bit) "16 bit" else "float32"}"
        return inputAudioFormat
    }

    private fun refreshIfNeeded() {
        val cfg = pending.get()
        if (cfg.version == applied) return
        applied = cfg.version
        preampLin = cfg.preampLin
        val coeffs = cfg.filters.mapNotNull { spec ->
            runCatching { EqMath.coeffs(spec, sampleRate) }.getOrNull()
        }
        biquads = Array(channels) { Array(coeffs.size) { i -> Biquad(coeffs[i]) } }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        refreshIfNeeded()
        val bytesPerSample = if (is16Bit) 2 else 4
        val frameBytes = channels * bytesPerSample
        val frames = inputBuffer.remaining() / frameBytes
        val out = replaceOutputBuffer(frames * frameBytes).order(ByteOrder.LITTLE_ENDIAN)
        val inp = inputBuffer.order(ByteOrder.LITTLE_ENDIAN)
        var bufferPeak = 0.0
        for (n in 0 until frames) {
            for (ch in 0 until channels) {
                var y = (if (is16Bit) inp.getShort() / 32768.0 else inp.getFloat().toDouble()) * preampLin
                for (bq in biquads[ch]) y = bq.process(y)
                frame[ch] = y
            }
            limiter.processFrame(frame)
            for (ch in 0 until channels) {
                val y = frame[ch].coerceIn(-1.0, 1.0) // red de seguridad; el limitador ya respeta el techo
                bufferPeak = max(bufferPeak, abs(y))
                if (is16Bit) out.putShort((y * 32767.0).toInt().toShort()) else out.putFloat(y.toFloat())
            }
        }
        out.flip()
        peakMeter = bufferPeak.toFloat()
    }

    override fun onFlush() {
        for (ch in biquads) for (bq in ch) bq.reset()
        limiter.reset()
    }

    override fun onReset() {
        applied = -1
        biquads = emptyArray()
        limiter.reset()
        peakMeter = 0f
    }
}
