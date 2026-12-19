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

/** Redondea el tono rápido a pasos de 0.5 dB dentro de ±12. */
fun snapTone(db: Double): Double = ((db / 0.5).roundToInt() * 0.5).coerceIn(-12.0, 12.0)

/** Tono rápido: graves (shelf 120 Hz), medios (campana 1.5 kHz) y agudos (shelf 6 kHz). Solo crea filtros de lo que se movió. */
fun toneFilters(bassDb: Double, midDb: Double, trebleDb: Double): List<cl.nexus.eq.dsp.FilterSpec> = buildList {
    if (bassDb != 0.0) add(cl.nexus.eq.dsp.FilterSpec(cl.nexus.eq.dsp.FilterType.LOWSHELF, 120.0, bassDb, 0.7))
    if (midDb != 0.0) add(cl.nexus.eq.dsp.FilterSpec(cl.nexus.eq.dsp.FilterType.PEAKING, 1500.0, midDb, 0.6))
    if (trebleDb != 0.0) add(cl.nexus.eq.dsp.FilterSpec(cl.nexus.eq.dsp.FilterType.HIGHSHELF, 6000.0, trebleDb, 0.7))
}

/**
 * Cadena de filtros: primero los del preset/AutoEQ, luego el tono rápido y al final solo las
 * bandas con ganancia ≠ 0 (las planas no gastan filtros ni CPU), con tope de [maxFilters].
 */
fun buildChain(
    base: List<cl.nexus.eq.dsp.FilterSpec>,
    bandGains: DoubleArray,
    maxFilters: Int = 20,
    tone: List<cl.nexus.eq.dsp.FilterSpec> = emptyList(),
): List<cl.nexus.eq.dsp.FilterSpec> =
    (base + tone + cl.nexus.eq.dsp.EqMath.bandsToFilters(bandGains).filter { it.gainDb != 0.0 }).take(maxFilters)
