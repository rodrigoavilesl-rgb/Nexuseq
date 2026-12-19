package cl.nexus.eq.dsp

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin

class EqAudioProcessorTest {
    private val ceiling = 10.0.pow(-1.0 / 20.0)

    private fun run16(p: EqAudioProcessor, channels: Int, rate: Int, amp: Double, freq: Double, frames: Int): ShortArray {
        p.configure(AudioProcessor.AudioFormat(rate, channels, C.ENCODING_PCM_16BIT))
        p.flush()
        val inp = ByteBuffer.allocate(frames * channels * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (n in 0 until frames) {
            val v = (amp * 32767 * sin(2 * PI * freq * n / rate)).toInt().toShort()
            repeat(channels) { inp.putShort(v) }
        }
        inp.flip()
        p.queueInput(inp)
        val out = p.output.order(ByteOrder.LITTLE_ENDIAN)
        val res = ShortArray(out.remaining() / 2)
        for (i in res.indices) res[i] = out.getShort()
        return res
    }

    @Test fun boostedSignal_isLimitedBelowCeiling_not_hardClipped() {
        val p = EqAudioProcessor()
        p.setChain(listOf(FilterSpec(FilterType.PEAKING, 1000.0, 12.0, 1.0)), 6.0)
        val out = run16(p, 2, 48000, 0.9, 1000.0, 48000)
        val peak = out.maxOf { abs(it.toInt()) } / 32768.0
        assertTrue("peak=$peak", peak <= ceiling + 0.002)
        assertTrue("peak=$peak", peak > 0.5) // el limitador no silencia
    }

    @Test fun flatChain_isTransparent() {
        val p = EqAudioProcessor()
        p.setChain(emptyList(), 0.0)
        val out = run16(p, 2, 48000, 0.3, 440.0, 4800)
        val expected = (0.3 * 32767 * sin(2 * PI * 440.0 * 100 / 48000)).toInt()
        assertEquals(expected.toDouble(), out[100 * 2].toDouble(), 3.0)
    }

    @Test fun formatLabel_reportsSampleRateAndEncoding() {
        val p = EqAudioProcessor()
        run16(p, 2, 96000, 0.1, 440.0, 960)
        assertEquals("96 kHz · 16 bit", p.format)
        p.configure(AudioProcessor.AudioFormat(44100, 2, C.ENCODING_PCM_FLOAT))
        assertEquals("44.1 kHz · float32", p.format)
    }

    @Test fun mono_works() {
        val p = EqAudioProcessor()
        p.setChain(emptyList(), 0.0)
        val out = run16(p, 1, 48000, 0.3, 440.0, 480)
        assertEquals(480, out.size)
    }

    @Test fun unsupported24bit_isRejected() {
        val p = EqAudioProcessor()
        try {
            p.configure(AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_24BIT))
            fail("esperaba UnhandledAudioFormatException")
        } catch (_: AudioProcessor.UnhandledAudioFormatException) {
        }
    }

    @Test fun invalidFilter_isSkipped_withoutCrash() {
        val p = EqAudioProcessor()
        p.setChain(listOf(FilterSpec(FilterType.PEAKING, 90000.0, 6.0, 1.0)), 0.0) // sobre Nyquist
        val out = run16(p, 2, 48000, 0.3, 440.0, 480)
        assertEquals(960, out.size)
    }

    @Test fun peakMeter_reportsOutputPeak() {
        val p = EqAudioProcessor()
        p.setChain(emptyList(), 0.0)
        run16(p, 2, 48000, 0.5, 440.0, 4800)
        assertTrue(p.peakMeter in 0.45f..0.52f)
    }
}

class EqAudioProcessorFloatTest {
    @Test fun float32_boostedSignal_isLimitedBelowCeiling() {
        val p = EqAudioProcessor()
        p.setChain(listOf(FilterSpec(FilterType.PEAKING, 1000.0, 12.0, 1.0)), 6.0)
        p.configure(AudioProcessor.AudioFormat(96000, 2, C.ENCODING_PCM_FLOAT))
        p.flush()
        val frames = 96000
        val inp = ByteBuffer.allocate(frames * 2 * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (n in 0 until frames) {
            val v = (0.9 * sin(2 * PI * 1000.0 * n / 96000)).toFloat()
            inp.putFloat(v); inp.putFloat(v)
        }
        inp.flip()
        p.queueInput(inp)
        val out = p.output.order(ByteOrder.LITTLE_ENDIAN)
        var peak = 0f
        while (out.remaining() >= 4) peak = maxOf(peak, abs(out.getFloat()))
        val ceiling = 10.0.pow(-1.0 / 20.0)
        assertTrue("peak=$peak", peak <= ceiling + 1e-4)
        assertTrue("peak=$peak", peak > 0.5f)
    }
}
