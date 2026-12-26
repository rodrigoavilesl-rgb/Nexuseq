package cl.nexus.eq.fx

import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

/** Momentos del ritual que tienen sonido. */
enum class Cue { CHARGE, LINK, SPEAKER, SOUND, POWER, SHUTDOWN }

/**
 * Sonidos de encendido sintetizados: relé y transformador de equipo antiguo, servos, cristal y reactor.
 * Estéreo intercalado a 48 kHz, con pico fijo en [PEAK] para no tapar la música ni saltar en un parlante chico.
 */
object ShipSynth {
    const val FS = 48000
    const val PEAK = 0.42

    private class Buf(sec: Double) {
        val n = (sec * FS).toInt(); val l = DoubleArray(n); val r = DoubleArray(n)
        inline fun add(at: Double, len: Double, pan: Double = 0.0, f: (t: Double) -> Double) {
            val s = (at * FS).toInt()
            for (i in 0 until (len * FS).toInt()) { val k = s + i; if (k >= n) break; val v = f(i.toDouble() / FS); l[k] += v * (1 - pan * 0.5); r[k] += v * (1 + pan * 0.5) }
        }
    }

    private fun env(t: Double, a: Double, d: Double) = (t / a).coerceAtMost(1.0) * exp(-t / d)
    private fun s(f: Double, t: Double) = sin(2 * PI * f * t)

    /** Golpe seco de relé o tecla mecánica. */
    private fun Buf.relay(at: Double, amp: Double, pan: Double, rnd: Random) {
        add(at, 0.09, pan) { t -> amp * (rnd.nextGaussian() * 0.5 * exp(-t / 0.0022) + s(1850.0, t) * 0.5 * exp(-t / 0.011) + s(620.0, t) * 0.7 * exp(-t / 0.018)) }
    }

    /** Pieza pesada que encaja. */
    private fun Buf.clunk(at: Double, amp: Double, pan: Double, rnd: Random) {
        add(at, 0.35, pan) { t ->
            amp * (s(92.0 + 40 * exp(-t * 40), t) * exp(-t / 0.07) + rnd.nextGaussian() * 0.25 * exp(-t / 0.006) +
                0.22 * s(413.0, t) * exp(-t / 0.09) + 0.16 * s(737.0, t) * exp(-t / 0.06) + 0.10 * s(1193.0, t) * exp(-t / 0.045))
        }
    }

    fun render(c: Cue): FloatArray {
        val rnd = Random(c.ordinal + 11L)
        val b = when (c) {
            Cue.CHARGE -> Buf(1.0).apply {
                var ph = 0.0
                add(0.0, 1.0) { t -> val f = 180 * 4.0.pow(t); ph += f / FS; (0.25 + 0.75 * t) * (sin(2 * PI * ph) * 0.5 + 0.22 * sin(4 * PI * ph) + 0.10 * sin(2 * PI * ph * 3 + 2 * s(11.0, t))) }
            }
            Cue.LINK -> Buf(1.0).apply {
                relay(0.0, 0.9, -0.5, rnd); relay(0.075, 0.6, 0.5, rnd)
                add(0.06, 0.92) { t -> (t / 0.25).coerceAtMost(1.0) * exp(-(t - 0.35).coerceAtLeast(0.0) / 0.16) * (0.30 * s(100.0, t) + 0.20 * s(200.0, t) + 0.10 * s(300.0, t) + 0.05 * s(500.0, t)) }
            }
            Cue.SPEAKER -> Buf(1.0).apply {
                var ph = 0.0
                add(0.0, 0.36, -0.4) { t -> ph += (190 + 170 * t / 0.36) / FS; val saw = 2 * (ph % 1.0) - 1; 0.20 * tanh(1.5 * saw) * (0.75 + 0.25 * s(34.0, t)) * (t / 0.03).coerceAtMost(1.0) * ((0.36 - t) / 0.04).coerceIn(0.0, 1.0) }
                clunk(0.36, 0.75, 0.3, rnd)
                add(0.56, 0.10, 0.3) { t -> 0.24 * s(1318.5, t) * env(t, 0.004, 0.05) }
                add(0.67, 0.25, 0.3) { t -> 0.24 * s(1760.0, t) * env(t, 0.004, 0.09) }
            }
            Cue.SOUND -> Buf(1.15).apply {
                for ((i, f) in listOf(440.0, 659.3, 880.0, 1318.5, 1760.0).withIndex()) add(i * 0.075, 1.0, (i - 2) * 0.4) { t ->
                    0.26 * env(t, 0.005, 0.34) * (s(f, t) + 0.35 * s(f * 2.01, t) * exp(-t / 0.12) + 0.12 * s(f * 3.98, t) * exp(-t / 0.05)) * (0.85 + 0.15 * s(7.0, t))
                }
                add(0.0, 1.15) { t -> 0.10 * sin(PI * t / 1.15) * (s(220.0, t) + s(330.6, t)) }
            }
            Cue.POWER -> Buf(2.3).apply {
                var ph = 0.0; var lp = 0.0
                add(0.0, 0.72) { t -> val f = 65 * 5.0.pow(t / 0.72); ph += f / FS; 0.42 * (t / 0.72).pow(1.4) * tanh(2 * sin(2 * PI * ph) + 0.6 * sin(4 * PI * ph)) }
                add(0.0, 0.78) { t -> val a = 0.02 + 0.22 * t; lp += a * (rnd.nextGaussian() - lp); 0.55 * (t / 0.78).pow(2.0) * lp }
                clunk(0.74, 0.9, 0.0, rnd)
                var kp = 0.0
                add(0.74, 0.9) { t -> kp += (62 + 95 * exp(-t * 26)) / FS; 1.0 * sin(2 * PI * kp) * exp(-t / 0.20) }
                for ((i, f) in listOf(146.8, 220.0, 293.7, 440.0, 587.3).withIndex()) for (d in listOf(-1, 1)) add(0.76, 1.5, d * 0.8) { t ->
                    val p = f * (1 + d * 0.0025)
                    var v = 0.0; for (k in 1..6) v += s(p * k, t) / k * exp(-t * k * 0.9)
                    0.085 / (1 + i * 0.25) * v * env(t, 0.02, 0.55)
                }
            }
            Cue.SHUTDOWN -> Buf(1.25).apply {
                var ph = 0.0
                add(0.0, 1.0) { t -> ph += (70 + 370 * exp(-t * 3.2)) / FS; 0.5 * (1 - t).pow(0.7) * (sin(2 * PI * ph) + 0.3 * sin(4 * PI * ph)) }
                relay(1.0, 0.8, 0.2, rnd)
            }
        }
        var p = 1e-9
        for (i in 0 until b.n) p = maxOf(p, abs(b.l[i]), abs(b.r[i]))
        val fade = FS / 50
        return FloatArray(b.n * 2) { i ->
            val k = i / 2; val e = ((b.n - 1 - k).toDouble() / fade).coerceAtMost(1.0) * ((k + 1) / 48.0).coerceAtMost(1.0)
            // Compresión suave: levanta zumbidos y acordes frente a los golpes.
            (tanh((if (i % 2 == 0) b.l[k] else b.r[k]) / p * 2.4) / tanh(2.4) * PEAK * e).toFloat()
        }
    }
}
