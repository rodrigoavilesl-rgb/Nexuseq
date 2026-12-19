package cl.nexus.eq.presets

import cl.nexus.eq.dsp.FilterSpec
import cl.nexus.eq.dsp.FilterType
import cl.nexus.eq.dsp.FilterType.HIGHPASS
import cl.nexus.eq.dsp.FilterType.HIGHSHELF
import cl.nexus.eq.dsp.FilterType.LOWPASS
import cl.nexus.eq.dsp.FilterType.LOWSHELF
import cl.nexus.eq.dsp.FilterType.PEAKING

data class Preset(
    val id: String,
    val name: String,
    val description: String,
    val filters: List<FilterSpec>,
    val category: String,
)

/**
 * Presets de fábrica. Las curvas de estudio y Harman son aproximaciones paramétricas
 * de 3–4 filtros a curvas objetivo publicadas; no son mediciones oficiales.
 */
object Presets {
    private const val BASE = "Base"
    private const val BAJOS = "Graves"
    private const val GENEROS = "Géneros"
    private const val VOZ = "Voz"
    private const val SITUACION = "Situación"
    const val ESTUDIO = "Estudio"
    const val HIFI = "Hi-Fi / Hi-Res"

    private fun f(type: FilterType, freq: Double, gain: Double = 0.0, q: Double = 0.707) =
        FilterSpec(type, freq, gain, q)

    val all: List<Preset> = listOf(
        Preset("plano", "Plano", "Sin correcciones", emptyList(), BASE),

        Preset("bass_boost", "Bass Boost", "Realce de graves con cuerpo", listOf(f(LOWSHELF, 110.0, 7.0, 0.7)), BAJOS),
        Preset(
            "bass_extremo", "Bass Extremo", "Sub y graves muy potentes, medios limpios",
            listOf(f(LOWSHELF, 120.0, 8.0, 0.7), f(PEAKING, 50.0, 2.5, 1.0), f(PEAKING, 300.0, -2.0, 1.0)), BAJOS,
        ),
        Preset("bass_reducer", "Bass Reducer", "Menos graves para parlantes pequeños o salas con eco", listOf(f(LOWSHELF, 120.0, -6.0, 0.7)), BAJOS),

        Preset(
            "electronica", "Electrónica", "Sub potente, agudos abiertos",
            listOf(f(LOWSHELF, 60.0, 4.5, 0.7), f(PEAKING, 250.0, -2.0, 1.2), f(HIGHSHELF, 9000.0, 2.5, 0.7)), GENEROS,
        ),
        Preset(
            "rock", "Rock", "Pegada en medios y presencia",
            listOf(f(LOWSHELF, 80.0, 3.0, 0.7), f(PEAKING, 400.0, -1.5, 1.0), f(PEAKING, 3500.0, 2.0, 1.0), f(HIGHSHELF, 10000.0, 2.0, 0.7)), GENEROS,
        ),
        Preset(
            "metal", "Metal", "Graves firmes, medios recortados, ataque y brillo",
            listOf(f(LOWSHELF, 80.0, 3.0, 0.7), f(PEAKING, 400.0, -3.0, 1.0), f(PEAKING, 3500.0, 2.5, 1.0), f(HIGHSHELF, 8000.0, 3.0, 0.7)), GENEROS,
        ),
        Preset(
            "pop", "Pop", "Balance general",
            listOf(f(PEAKING, 100.0, 1.5, 0.8), f(PEAKING, 3000.0, 1.0, 1.0), f(HIGHSHELF, 10000.0, 1.5, 0.7)), GENEROS,
        ),
        Preset(
            "hiphop", "Hip-Hop", "Bombo profundo y voz adelante",
            listOf(f(LOWSHELF, 70.0, 5.5, 0.7), f(PEAKING, 250.0, -1.5, 1.0), f(PEAKING, 3000.0, 1.5, 1.0), f(HIGHSHELF, 10000.0, 1.5, 0.7)), GENEROS,
        ),
        Preset(
            "jazz", "Jazz", "Calidez y aire suave",
            listOf(f(LOWSHELF, 120.0, 1.5, 0.7), f(PEAKING, 2000.0, 1.0, 0.9), f(HIGHSHELF, 8000.0, 1.0, 0.7)), GENEROS,
        ),
        Preset("clasica", "Clásica", "Respiración y detalle", listOf(f(LOWSHELF, 120.0, 1.0, 0.7), f(HIGHSHELF, 8000.0, 1.5, 0.7)), GENEROS),

        Preset(
            "voces", "Voces", "Claridad vocal, limpia barro",
            listOf(f(HIGHPASS, 80.0), f(PEAKING, 300.0, -1.5, 1.2), f(PEAKING, 3000.0, 2.0, 1.0)), VOZ,
        ),
        Preset(
            "podcast", "Podcast", "Voz hablada: sin retumbo, presencia y sibilancia controlada",
            listOf(f(HIGHPASS, 90.0), f(PEAKING, 200.0, -2.0, 1.0), f(PEAKING, 3000.0, 2.5, 1.0), f(PEAKING, 6500.0, -2.0, 2.0)), VOZ,
        ),

        Preset(
            "cine", "Cine", "Efectos con peso y diálogo claro",
            listOf(f(LOWSHELF, 80.0, 4.0, 0.7), f(PEAKING, 2500.0, 1.5, 1.0), f(HIGHSHELF, 9000.0, 2.5, 0.7)), SITUACION,
        ),
        Preset(
            "ruta", "Ruta (auto)", "Compensa ruido de rodado y motor",
            listOf(f(LOWSHELF, 80.0, 5.0, 0.7), f(PEAKING, 250.0, -1.0, 1.0), f(PEAKING, 2500.0, 2.0, 0.9), f(HIGHSHELF, 8000.0, 3.0, 0.7)), SITUACION,
        ),
        Preset(
            "nocturno", "Nocturno", "Escucha a bajo volumen sin cansar",
            listOf(f(LOWSHELF, 100.0, 3.0, 0.7), f(PEAKING, 2000.0, -1.5, 0.9), f(HIGHSHELF, 8000.0, -2.5, 0.7)), SITUACION,
        ),
        Preset(
            "audifonos", "Audífonos", "Cuerpo en graves y sibilancia domada",
            listOf(f(LOWSHELF, 90.0, 2.5, 0.7), f(PEAKING, 3000.0, -1.5, 1.0), f(PEAKING, 8000.0, -1.5, 2.0)), SITUACION,
        ),
        Preset(
            "parlante_pequeno", "Parlante pequeño", "Protege el parlante y refuerza medios-graves",
            listOf(f(HIGHPASS, 70.0, 0.0, 0.9), f(PEAKING, 160.0, 3.0, 0.8), f(PEAKING, 3000.0, 1.5, 1.0), f(HIGHSHELF, 9000.0, 2.0, 0.7)), SITUACION,
        ),
        Preset(
            "loudness", "Loudness", "Graves y agudos compensados",
            listOf(f(LOWSHELF, 100.0, 5.0, 0.7), f(PEAKING, 3000.0, -1.0, 0.8), f(HIGHSHELF, 8000.0, 4.0, 0.7)), SITUACION,
        ),
        Preset(
            "claridad", "Claridad", "Menos barro, más detalle",
            listOf(f(PEAKING, 300.0, -2.0, 1.0), f(PEAKING, 4000.0, 2.5, 1.0), f(HIGHSHELF, 10000.0, 2.0, 0.7)), SITUACION,
        ),

        Preset(
            "estudio_referencia", "Referencia de estudio", "Respuesta plana con corte subsónico a 22 Hz",
            listOf(f(HIGHPASS, 22.0)), ESTUDIO,
        ),
        Preset(
            "bbc_dip", "BBC Dip", "Caída suave 1.5–4 kHz de monitores BBC: escucha larga sin fatiga",
            listOf(f(PEAKING, 2500.0, -3.0, 0.8)), ESTUDIO,
        ),
        Preset(
            "harman_sala", "Harman · parlantes", "Objetivo tipo Harman para parlantes en sala: graves con cuerpo y agudos en descenso",
            listOf(f(LOWSHELF, 100.0, 5.0, 0.7), f(HIGHSHELF, 2500.0, -2.0, 0.5)), ESTUDIO,
        ),
        Preset(
            "harman_over_ear", "Harman · over-ear", "Aproximación al objetivo Harman over-ear sobre un audífono plano",
            listOf(f(LOWSHELF, 105.0, 5.0, 0.7), f(PEAKING, 3000.0, 2.0, 1.0), f(HIGHSHELF, 10000.0, -2.0, 0.7)), ESTUDIO,
        ),
        Preset(
            "harman_in_ear", "Harman · in-ear", "Aproximación al objetivo Harman in-ear sobre un intra plano",
            listOf(f(LOWSHELF, 105.0, 7.0, 0.7), f(PEAKING, 2800.0, 2.0, 1.0), f(HIGHSHELF, 9000.0, -2.0, 0.7)), ESTUDIO,
        ),
        Preset(
            "mezcla_translation", "Mezcla · translation", "Banda 400 Hz–6 kHz tipo Auratone/radio para probar si la mezcla se sostiene",
            listOf(f(HIGHPASS, 400.0, 0.0, 0.9), f(LOWPASS, 6000.0, 0.0, 0.8)), ESTUDIO,
        ),
        Preset(
            "master_aire", "Mastering · aire", "Aire en agudos con subsónico limpio",
            listOf(f(HIGHPASS, 25.0), f(HIGHSHELF, 12000.0, 2.5, 0.6), f(PEAKING, 250.0, -1.0, 0.8)), ESTUDIO,
        ),

        Preset(
            "hires_aire", "Hi-Res · aire", "Extensión suave 10–16 kHz para archivos de alta resolución",
            listOf(f(HIGHSHELF, 10000.0, 2.0, 0.6), f(PEAKING, 16000.0, 1.5, 0.7)), HIFI,
        ),
        Preset(
            "audiofilo_tilt", "Audiófilo · tilt cálido", "Inclinación suave: más cuerpo, menos filo, para escucha larga",
            listOf(f(LOWSHELF, 150.0, 1.5, 0.5), f(HIGHSHELF, 5000.0, -1.5, 0.5)), HIFI,
        ),
        Preset(
            "iso226_bajo_volumen", "Bajo volumen (ISO 226)", "Compensa la menor sensibilidad del oído a graves y agudos a volumen bajo",
            listOf(f(LOWSHELF, 100.0, 6.5, 0.6), f(PEAKING, 3500.0, -1.0, 0.8), f(HIGHSHELF, 10000.0, 3.0, 0.7)), HIFI,
        ),
    )

    private val index = all.associateBy { it.id }

    fun byId(id: String): Preset? = index[id]
}
