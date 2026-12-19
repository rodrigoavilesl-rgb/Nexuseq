package cl.nexus.eq.dsp

/** Un biquad con estado (un canal). */
class Biquad(private var c: BiquadCoeffs) {
    private var z1 = 0.0
    private var z2 = 0.0

    fun setCoeffs(n: BiquadCoeffs) {
        c = n
    }

    fun process(x: Double): Double {
        val y = c.b0 * x + z1
        z1 = c.b1 * x - c.a1 * y + z2
        z2 = c.b2 * x - c.a2 * y
        return y
    }

    fun reset() {
        z1 = 0.0
        z2 = 0.0
    }
}
