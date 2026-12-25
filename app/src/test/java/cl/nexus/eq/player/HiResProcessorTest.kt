package cl.nexus.eq.player

import androidx.media3.common.C
import cl.nexus.eq.dsp.DacConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class HiResProcessorTest {
    /** Mismo tono en 16, 24, 32 bit y float: la salida debe coincidir y no tocar el buffer de entrada. */
    @Test fun allPcmFormats_giveTheSameSignal() {
        val n = 4800
        fun sample(i: Int) = 0.5 * sin(2 * PI * 440 * i / 48000)
        val cases = listOf(C.ENCODING_PCM_16BIT to 2, C.ENCODING_PCM_24BIT to 3, C.ENCODING_PCM_32BIT to 4, C.ENCODING_PCM_FLOAT to 4)
        val outs = cases.map { (enc, size) ->
            val p = HiResProcessor(); p.dac = DacConfig(2)
            assertEquals(96000, p.configure(48000, 2, enc))
            val b = ByteBuffer.allocate(n * 2 * size).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until n) repeat(2) {
                val v = sample(i)
                when (enc) {
                    C.ENCODING_PCM_16BIT -> b.putShort((v * 32768).toInt().toShort())
                    C.ENCODING_PCM_24BIT -> { val x = (v * 8388608).toInt(); b.put(x.toByte()); b.put((x shr 8).toByte()); b.put((x shr 16).toByte()) }
                    C.ENCODING_PCM_32BIT -> b.putInt((v * 2147483647).toInt())
                    else -> b.putFloat(v.toFloat())
                }
            }
            b.flip()
            val o = p.process(b)
            assertEquals(0, b.position()); assertEquals(n * 2 * 2 * 4, o.remaining())
            FloatArray(o.remaining() / 4).also { f -> o.asFloatBuffer().get(f) }
        }
        for (o in outs.drop(1)) for (i in o.indices) assertTrue(abs(o[i] - outs.last()[i]) < 1e-6)
        for (i in outs[0].indices) assertTrue(abs(outs[0][i] - outs.last()[i]) < 1e-4)
    }

    @Test fun formatLabel_showsWholeChain() {
        val p = HiResProcessor(); p.dac = DacConfig(4); p.configure(44100, 2, C.ENCODING_PCM_24BIT)
        assertEquals("44,1 kHz · 24 bit  →  176,4 kHz · float 32", p.format)
    }
}
