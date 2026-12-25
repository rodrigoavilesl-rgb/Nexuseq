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
)

object SoundEngine {
    const val MAX_TOTAL_DB = 12.0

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
        val chain = if (s.adaptive) s.filters + adaptiveFilters(attenuationDb) else s.filters
        val pre = if (s.autoPreamp) EqMath.autoPreampDb(chain) else s.preampDb
        val gain = (pre + s.ampDb).coerceAtMost(MAX_TOTAL_DB)
        if (s.bypass) {
            // Original al mismo volumen percibido que lo procesado, sin pasar de 0 dB.
            return EnginePlan(emptyList(), (gain + Loudness.gainDb(chain)).coerceAtMost(0.0), false, 0.0, 1.0, 0.0, -1.0)
        }
        val hot = gain > 0.0 || s.ampDb > 0.0
        return when (s.dynamics) {
            Dynamics.PURA -> EnginePlan(chain, gain, hot, -14.0, 2.0, 0.0, if (hot) HOT_LIMIT else -1.0)
            Dynamics.DENSA -> EnginePlan(chain, gain, true, -26.0, 1.7, 2.0, HOT_LIMIT)
            Dynamics.NOCTURNA -> EnginePlan(chain, gain, true, -36.0, 2.6, 5.0, HOT_LIMIT)
        }
    }

    /**
     * El limitador de Android mide energía media del bloque (RMS), no picos. Con el umbral a −1 dB, como en v2.5,
     * los picos de la música (8–12 dB sobre el RMS) ya venían recortados. Con ganancia extra se limita antes.
     */
    const val HOT_LIMIT = -9.0
}
