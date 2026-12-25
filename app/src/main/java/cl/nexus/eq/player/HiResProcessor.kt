package cl.nexus.eq.player

import androidx.media3.common.C
import cl.nexus.eq.dsp.DacConfig
import cl.nexus.eq.dsp.FilterSpec
import cl.nexus.eq.dsp.HiResCore
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.max

/** Puente entre bytes PCM (16/24/32 bit o float) y [HiResCore]; siempre entrega float de 32 bit. */
class HiResProcessor {
    private class Chain(val filters: List<FilterSpec>, val gainDb: Double)

    private val chain = AtomicReference(Chain(emptyList(), 0.0))
    private var applied: Chain? = null
    private var core: HiResCore? = null
    private var encoding = C.ENCODING_PCM_16BIT
    private var frame = DoubleArray(2)

    @Volatile var dac = DacConfig()
    @Volatile var peak = 0f; private set
    @Volatile var reductionDb = 0f; private set
    @Volatile var format = "—"; private set

    fun setChain(filters: List<FilterSpec>, gainDb: Double) = chain.set(Chain(filters.toList(), gainDb))

    /** Devuelve la frecuencia de salida. */
    fun configure(sampleRate: Int, channels: Int, pcmEncoding: Int): Int {
        require(isSupported(pcmEncoding)) { "PCM no soportado: $pcmEncoding" }
        encoding = pcmEncoding
        frame = DoubleArray(channels)
        core = HiResCore(sampleRate.toDouble(), channels, dac)
        applied = null
        val out = core!!.outRate
        format = "${khz(sampleRate)} · ${bits(pcmEncoding)}  →  ${khz(out)} · float 32"
        return out
    }

    fun flush() {
        val c = core ?: return
        core = HiResCore(c.fs, c.channels, c.config)
        applied = null
    }

    /** Procesa lo que queda en [input] sin mover su posición. */
    fun process(input: ByteBuffer): ByteBuffer {
        val c = core ?: error("sin configurar")
        val ch = chain.get()
        if (ch !== applied) { c.setChain(ch.filters, ch.gainDb); applied = ch }
        val inp = input.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val frames = inp.remaining() / (bytes(encoding) * c.channels)
        val out = ByteBuffer.allocateDirect(frames * c.factor * c.channels * 4).order(ByteOrder.nativeOrder())
        var p = 0.0; var red = 0.0
        repeat(frames) {
            for (i in 0 until c.channels) frame[i] = read(inp)
            c.process(frame, 0) { o ->
                for (i in 0 until c.channels) { p = max(p, abs(o[i])); out.putFloat(o[i].toFloat()) }
            }
            red = max(red, c.reductionDb)
        }
        peak = p.toFloat(); reductionDb = red.toFloat()
        out.flip()
        return out
    }

    private fun read(b: ByteBuffer): Double = when (encoding) {
        C.ENCODING_PCM_16BIT -> b.getShort() / 32768.0
        C.ENCODING_PCM_24BIT -> {
            val lo = b.get().toInt() and 0xff; val mid = b.get().toInt() and 0xff; val hi = b.get().toInt()
            ((hi shl 16) or (mid shl 8) or lo) / 8388608.0
        }
        C.ENCODING_PCM_32BIT -> b.getInt() / 2147483648.0
        else -> b.getFloat().toDouble()
    }

    companion object {
        fun isSupported(e: Int) = e == C.ENCODING_PCM_16BIT || e == C.ENCODING_PCM_24BIT || e == C.ENCODING_PCM_32BIT || e == C.ENCODING_PCM_FLOAT
        private fun bytes(e: Int) = when (e) { C.ENCODING_PCM_16BIT -> 2; C.ENCODING_PCM_24BIT -> 3; else -> 4 }
        private fun bits(e: Int) = when (e) { C.ENCODING_PCM_16BIT -> "16 bit"; C.ENCODING_PCM_24BIT -> "24 bit"; C.ENCODING_PCM_32BIT -> "32 bit"; else -> "float 32" }
        private fun khz(r: Int): String { val k = r / 1000.0; return (if (k % 1.0 == 0.0) k.toInt().toString() else k.toString().replace('.', ',')) + " kHz" }
    }
}
