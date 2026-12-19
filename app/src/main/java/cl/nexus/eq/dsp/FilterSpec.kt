package cl.nexus.eq.dsp

/** Un filtro paramétrico. [gainDb] se ignora en LOWPASS/HIGHPASS. */
data class FilterSpec(
    val type: FilterType,
    val freq: Double,
    val gainDb: Double = 0.0,
    val q: Double = 0.707,
)
