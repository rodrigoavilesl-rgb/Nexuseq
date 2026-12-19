package cl.nexus.eq.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin

class PeakLimiterTest {
    private val fs = 48000.0
    private val ceiling = 10.0.pow(-1.0 / 20.0) // -1 dBFS

    private fun limiter() = PeakLimiter(ceilingDb = -1.0).also { it.configure(fs) }

    @Test fun loudSine_neverExceedsCeiling_fromTheFirstSample() {
        val l = limiter()
        val frame = DoubleArray(2)
        var maxOut = 0.0
        for (n in 0 until 48000) {
            val x = 2.0 * sin(2 * PI * 1000 * n / fs) // +6 dBFS
            frame[0] = x; frame[1] = x
            l.processFrame(frame)
            maxOut = maxOf(maxOut, abs(frame[0]), abs(frame[1]))
        }
        assertTrue("max=$maxOut", maxOut <= ceiling + 1e-9)
    }

    @Test fun quietSignal_passesUnchanged() {
        val l = limiter()
        val frame = DoubleArray(1)
        for (n in 0 until 4800) {
            val x = 0.5 * sin(2 * PI * 440 * n / fs)
            frame[0] = x
            l.processFrame(frame)
            assertEquals(x, frame[0], 0.001)
        }
    }

    @Test fun silence_staysSilent_noNaN() {
        val l = limiter()
        val frame = DoubleArray(2)
        repeat(1000) {
            frame[0] = 0.0; frame[1] = 0.0
            l.processFrame(frame)
            assertFalse(frame[0].isNaN() || frame[1].isNaN())
            assertEquals(0.0, frame[0], 0.0)
        }
    }

    @Test fun stereo_sharesOneGain_soImageDoesNotShift() {
        val l = limiter()
        val frame = doubleArrayOf(2.0, 0.1)
        l.processFrame(frame)
        assertEquals(frame[0] / 2.0, frame[1] / 0.1, 1e-9)
    }

    @Test fun gainRecoversAfterBurst() {
        val l = limiter()
        val frame = DoubleArray(1)
        frame[0] = 4.0
        l.processFrame(frame)
        var last = 0.0
        repeat((fs * 0.5).toInt()) {
            frame[0] = 0.1
            l.processFrame(frame)
            last = frame[0]
        }
        assertEquals(0.1, last, 0.002)
    }

    @Test fun peak_tracksOutputPeak() {
        val l = limiter()
        val frame = doubleArrayOf(3.0)
        l.processFrame(frame)
        assertEquals(ceiling, l.peak, 1e-9)
        l.reset()
        assertEquals(0.0, l.peak, 0.0)
    }
}
