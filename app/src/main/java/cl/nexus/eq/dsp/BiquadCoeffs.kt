package cl.nexus.eq.dsp

/** Coeficientes normalizados (a0 = 1) de un biquad forma directa II transpuesta. */
data class BiquadCoeffs(
    val b0: Double,
    val b1: Double,
    val b2: Double,
    val a1: Double,
    val a2: Double,
)
