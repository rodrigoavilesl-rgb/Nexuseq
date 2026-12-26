package cl.nexus.eq.system

import cl.nexus.eq.dsp.EqMath
import cl.nexus.eq.dsp.FilterSpec
import cl.nexus.eq.dsp.FilterType
import cl.nexus.eq.dsp.Loudness

/** Compresor multibanda de sistema. PURA no toca la dinámica. */
enum class Dynamics(val label: String, val hint: String) {
    PURA("Pura", "Respeta la dinámica original"),
    DENSA("Densa", "Más cuerpo y pegada pareja"),
    NOCTURNA("Nocturna", "Acerca lo suave y frena lo fuerte"),
}

/** Todo lo que define el sonido en modo sistema. */
data class SoundState(
    val filters: List<FilterSpec> = emptyList(),
    val preampDb: Double = 0.0,
    val autoPreamp: Boolean = true,
    val ampDb: Double = 0.0,
    val dynamics: Dynamics = Dynamics.PURA,
    val adaptive: Boolean = false,
    /** Mientras es true suena el original, igualado en volumen. */
    val bypass: Boolean = false,
    /** Limpieza del parlante, 0..4: cada paso le entrega menos grave fuerte y 1 dB menos de nivel. */
    val clean: Int = 0,
    /** Refuerzo grave y estéreo, en %. */
    val boost: Int = 0,
    val space: Int = 0,
)

/** Parámetros ya resueltos para el motor. */
data class EnginePlan(
    val filters: List<FilterSpec>,
    val inputGainDb: Double,
    val compress: Boolean,
    val thresholdDb: Double,
    val ratio: Double,
    val makeupDb: Double,
    val limiterDb: Double,
    /** Umbral del control de graves (bajo 120 Hz), a la entrada del compresor. null = libre. */
    val lowThresholdDb: Double? = null,
)

object SoundEngine {
    const val MAX_TOTAL_DB = 12.0
    const val MAX_CLEAN = 4
    /** Un filtro cambia la forma de la onda: puede subir los picos cerca de 1 dB aunque solo recorte. */
    const val MARGIN_DB = 1.0
    private const val SPACE_DB = 3.0
    private const val BOOST_DB = 8.0

    /** Refuerzo grave propio. Reemplaza al BassBoost de Android, que sumaba nivel sin descontarlo y recortaba la señal. */
    fun boostFilters(pct: Int): List<FilterSpec> = if (pct <= 0) emptyList() else listOf(FilterSpec(FilterType.LOWSHELF, 90.0, BOOST_DB * pct.coerceAtMost(100) / 100, 0.7))

    /**
     * Sonoridad adaptativa: al bajar el volumen el oído pierde graves (y algo de agudos) más rápido que medios,
     * como describe ISO 226. Compensa cerca de la mitad de esa pérdida, según cuánto se ha bajado el volumen.
     */
    fun adaptiveFilters(attenuationDb: Double): List<FilterSpec> {
        val a = (attenuationDb - 6.0).coerceIn(0.0, 34.0)
        val low = (a * 0.22).coerceAtMost(6.0)
        val high = (a * 0.06).coerceAtMost(1.5)
        if (low < 0.25) return emptyList()
        return listOf(FilterSpec(FilterType.LOWSHELF, 100.0, low, 0.6), FilterSpec(FilterType.HIGHSHELF, 10000.0, high, 0.7))
    }

    fun plan(s: SoundState, attenuationDb: Double = 0.0): EnginePlan {
        val chain = s.filters + boostFilters(s.boost) + if (s.adaptive) adaptiveFilters(attenuationDb) else emptyList()
        val clean = s.clean.coerceIn(0, MAX_CLEAN)
        val pre = if (s.autoPreamp) EqMath.autoPreampDb(chain) - (if (chain.isEmpty()) 0.0 else MARGIN_DB) else s.preampDb
        val gain = (pre + s.ampDb - SPACE_DB * s.space / 100 - clean).coerceAtMost(MAX_TOTAL_DB)
        if (s.bypass) {
            // Original al mismo volumen percibido que lo procesado, sin pasar de 0 dB.
            return EnginePlan(emptyList(), (gain + Loudness.gainDb(chain)).coerceAtMost(0.0), false, 0.0, 1.0, 0.0, -1.0)
        }
        val hot = gain > 0.0 || s.ampDb > 0.0
        // Se controla el grave que sale, no el que entra: se descuenta lo que el ecualizador le va a sumar después.
        val low = if (clean == 0) null else CLEAN_TOP_DB - 3.0 * clean - if (chain.isEmpty()) 0.0 else EqMath.responseDb(chain, EqMath.DEFAULT_FS, doubleArrayOf(80.0))[0]
        return when (s.dynamics) {
            Dynamics.PURA -> EnginePlan(chain, gain, hot, -18.0, 2.5, 0.0, if (hot) HOT_LIMIT else -1.0, low)
            Dynamics.DENSA -> EnginePlan(chain, gain, true, -26.0, 1.7, 2.0, HOT_LIMIT, low)
            Dynamics.NOCTURNA -> EnginePlan(chain, gain, true, -36.0, 2.6, 5.0, HOT_LIMIT, low)
        }
    }

    /**
     * El limitador de Android mide energía media del bloque (RMS), no picos. Con el umbral a −1 dB, como en v2.5,
     * los picos de la música (8–12 dB sobre el RMS) ya venían recortados. Con ganancia extra se limita antes: −13 deja
     * los picos bajo 0 dB en la simulación del motor (con −9 pasaban hasta 2,7 dB).
     */
    const val HOT_LIMIT = -13.0
    private const val CLEAN_TOP_DB = -9.0
}
