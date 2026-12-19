package cl.nexus.eq.ui

import kotlin.math.roundToInt

const val MAX_AMP_DB = 12.0
const val AMP_STEP_DB = 0.5

/** Limita el amplificador al rango 0..+12 dB. */
fun clampAmp(db: Double): Double = db.coerceIn(0.0, MAX_AMP_DB)

/** Redondea al paso de 0.5 dB dentro del rango. */
fun snapAmp(db: Double): Double = clampAmp((db / AMP_STEP_DB).roundToInt() * AMP_STEP_DB)

/** Ganancia total de entrada: preamp (auto o manual) + amplificador, con tope de +12 dB. */
fun totalGainDb(preampDb: Double, ampDb: Double): Double = (preampDb + ampDb).coerceAtMost(MAX_AMP_DB)
