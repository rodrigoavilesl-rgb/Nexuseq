package cl.nexus.eq.ui

import cl.nexus.eq.dsp.DacConfig
import cl.nexus.eq.dsp.DacFilter
import cl.nexus.eq.dsp.EqMath
import cl.nexus.eq.dsp.FilterSpec
import cl.nexus.eq.dsp.FilterType
import cl.nexus.eq.system.Dynamics
import cl.nexus.eq.system.SoundState
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/** Sobre +6 dB el limitador ya solo aplasta: no suena más fuerte, suena peor. */
const val MAX_AMP_DB = 6.0
const val AMP_STEP_DB = 0.5

/** Limita el amplificador al rango 0..+6 dB. */
fun clampAmp(db: Double): Double = db.coerceIn(0.0, MAX_AMP_DB)

/** Redondea al paso de 0.5 dB dentro del rango. */
fun snapAmp(db: Double): Double = clampAmp((db / AMP_STEP_DB).roundToInt() * AMP_STEP_DB)

/** Ganancia total de entrada: preamp (auto o manual) + amplificador, con tope de +12 dB. */
fun totalGainDb(preampDb: Double, ampDb: Double): Double = (preampDb + ampDb).coerceAtMost(12.0)

/** Redondea el tono rápido a pasos de 0.5 dB dentro de ±12. */
fun snapTone(db: Double): Double = ((db / 0.5).roundToInt() * 0.5).coerceIn(-12.0, 12.0)

/** Tono rápido: graves (shelf 120 Hz), medios (campana 1.5 kHz) y agudos (shelf 6 kHz). Solo crea filtros de lo que se movió. */
fun toneFilters(bassDb: Double, midDb: Double, trebleDb: Double): List<FilterSpec> = buildList {
    if (bassDb != 0.0) add(FilterSpec(FilterType.LOWSHELF, 120.0, bassDb, 0.7))
    if (midDb != 0.0) add(FilterSpec(FilterType.PEAKING, 1500.0, midDb, 0.6))
    if (trebleDb != 0.0) add(FilterSpec(FilterType.HIGHSHELF, 6000.0, trebleDb, 0.7))
}

/**
 * Cadena de filtros: primero los del preset/AutoEQ, luego el tono rápido y al final solo las
 * bandas con ganancia ≠ 0 (las planas no gastan filtros ni CPU), con tope de [maxFilters].
 */
fun buildChain(
    base: List<FilterSpec>,
    bandGains: DoubleArray,
    maxFilters: Int = 20,
    tone: List<FilterSpec> = emptyList(),
): List<FilterSpec> = (base + tone + EqMath.bandsToFilters(bandGains).filter { it.gainDb != 0.0 }).take(maxFilters)

/** Todo lo que el usuario ajusta. Se guarda completo: al reiniciar el teléfono Spotify recupera el mismo sonido. */
data class EqSettings(
    val presetId: String = "plano",
    val presetName: String = "Plano",
    val base: List<FilterSpec> = emptyList(),
    val bands: List<Double> = List(10) { 0.0 },
    val bass: Double = 0.0,
    val mid: Double = 0.0,
    val treble: Double = 0.0,
    val amp: Double = 0.0,
    val autoPreamp: Boolean = true,
    val manualPreamp: Double = 0.0,
    val space: Int = 0,
    val bassBoost: Int = 0,
    val dynamics: Dynamics = Dynamics.PURA,
    val adaptive: Boolean = false,
    val dac: DacConfig = DacConfig(),
    /** Fuerza del preset en %: escala sus realces y recortes. 100 = como fue diseñado. */
    val strength: Int = 100,
) {
    fun chain(): List<FilterSpec> = buildChain(base.map { it.copy(gainDb = (it.gainDb * strength / 100).coerceIn(-15.0, 12.0)) }, bands.toDoubleArray(), MAX_FILTERS, toneFilters(bass, mid, treble))

    /** [extra]: correcciones del parlante; no gastan el cupo de filtros del usuario. */
    fun sound(bypass: Boolean = false, extra: List<FilterSpec> = emptyList(), clean: Int = 0) =
        SoundState(chain() + extra, manualPreamp, autoPreamp, amp, dynamics, adaptive, bypass, clean, bassBoost, space)

    /** Hay algo sumando nivel además del preset. Sobrevive al cambio de preset, por eso se avisa en el Puente. */
    val boosted: Boolean get() = amp > 0 || bassBoost > 0 || space > 0

    fun toJson(): String = JSONObject()
        .put("v", 3).put("presetId", presetId).put("presetName", presetName)
        .put("base", JSONArray().also { a ->
            base.forEach { a.put(JSONObject().put("t", it.type.name).put("f", it.freq).put("g", it.gainDb).put("q", it.q)) }
        })
        .put("bands", JSONArray().also { a -> bands.forEach { a.put(it) } })
        .put("bass", bass).put("mid", mid).put("treble", treble).put("amp", amp)
        .put("autoPreamp", autoPreamp).put("manualPreamp", manualPreamp)
        .put("space", space).put("bassBoost", bassBoost)
        .put("dynamics", dynamics.name).put("adaptive", adaptive)
        .put("strength", strength).put("os", dac.oversample).put("fir", dac.filter.name).put("tube", dac.tube).put("cross", dac.crossfeed).put("width", dac.width)
        .toString()

    companion object {
        const val MAX_FILTERS = 20
        const val KEY = "settings_v3"

        /** Tolera textos viejos, incompletos o corruptos: lo que falte vuelve a su valor inicial. */
        fun fromJson(s: String?): EqSettings {
            if (s == null) return EqSettings()
            return runCatching {
                val o = JSONObject(s)
                val d = EqSettings()
                val fa = o.optJSONArray("base") ?: JSONArray()
                val ba = o.optJSONArray("bands")
                EqSettings(
                    presetId = o.optString("presetId", d.presetId),
                    presetName = o.optString("presetName", d.presetName),
                    base = List(fa.length()) { i ->
                        val f = fa.getJSONObject(i)
                        FilterSpec(FilterType.valueOf(f.getString("t")), f.getDouble("f"), f.getDouble("g"), f.getDouble("q"))
                    }.take(MAX_FILTERS),
                    bands = List(10) { i -> snapTone(ba?.optDouble(i, 0.0) ?: 0.0) },
                    bass = snapTone(o.optDouble("bass", 0.0)), mid = snapTone(o.optDouble("mid", 0.0)), treble = snapTone(o.optDouble("treble", 0.0)),
                    amp = snapAmp(o.optDouble("amp", 0.0)),
                    autoPreamp = o.optBoolean("autoPreamp", true),
                    manualPreamp = o.optDouble("manualPreamp", 0.0).coerceIn(-24.0, 12.0),
                    space = o.optInt("space", 0).coerceIn(0, 100), bassBoost = o.optInt("bassBoost", 0).coerceIn(0, 100),
                    dynamics = runCatching { Dynamics.valueOf(o.optString("dynamics")) }.getOrDefault(Dynamics.PURA),
                    adaptive = o.optBoolean("adaptive", false),
                    dac = DacConfig(
                        o.optInt("os", 2), runCatching { DacFilter.valueOf(o.optString("fir")) }.getOrDefault(DacFilter.LINEAL),
                        o.optDouble("tube", 0.0).coerceIn(0.0, 1.0), o.optDouble("cross", 0.0).coerceIn(0.0, 1.0), o.optDouble("width", 1.0).coerceIn(0.0, 2.0),
                    ),
                    strength = o.optInt("strength", 100).coerceIn(50, 200),
                )
            }.getOrDefault(EqSettings())
        }
    }
}
