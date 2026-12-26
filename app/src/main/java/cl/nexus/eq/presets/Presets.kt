package cl.nexus.eq.presets

import cl.nexus.eq.dsp.FilterSpec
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
    /** De dónde viene la idea original (Spotify, Winamp, Android…). Vacío = propio de NEXUS.EQ. */
    val origin: String = "",
)

/**
 * Biblioteca v5. Reglas de diseño (verificadas en PresetsTest):
 *  - refuerzo máximo 7 dB (9 solo en Bass Extremo): deja margen y evita que «suene mejor» solo por volumen;
 *  - si un preset sube los graves con fuerza, 300 Hz queda plano o recortado para que no se embarre;
 *  - nada sobre +3 dB entre 2,5 y 5 kHz, la zona que más cansa el oído.
 * Las curvas de estudio y Harman son aproximaciones paramétricas a objetivos publicados, no mediciones.
 */
object Presets {
    const val BASE = "Base"
    const val METAL = "Metal"
    const val GENEROS = "Géneros"
    const val GRAVES = "Graves y agudos"
    const val VOZ = "Voz"
    const val SITUACION = "Situación"
    const val ESTUDIO = "Estudio"
    const val HIFI = "Hi-Fi / Hi-Res"
    /** Curvas de la versión 2.5 tal como eran, para quien las prefiere. No siguen las reglas de arriba. */
    const val CLASICOS = "Clásicos 2.5"

    private fun ls(f: Double, g: Double, q: Double = 0.7) = FilterSpec(LOWSHELF, f, g, q)
    private fun hs(f: Double, g: Double, q: Double = 0.7) = FilterSpec(HIGHSHELF, f, g, q)
    private fun pk(f: Double, g: Double, q: Double = 1.0) = FilterSpec(PEAKING, f, g, q)
    private fun hp(f: Double, q: Double = 0.707) = FilterSpec(HIGHPASS, f, 0.0, q)
    private fun lp(f: Double, q: Double = 0.707) = FilterSpec(LOWPASS, f, 0.0, q)

    private fun p(id: String, cat: String, name: String, desc: String, origin: String, vararg f: FilterSpec) =
        Preset(id, name, desc, f.toList(), cat, origin)

    val all: List<Preset> = listOf(
        p("plano", BASE, "Plano", "Sin correcciones: la mezcla tal como salió del estudio", "Spotify · Android"),

        // ── Metal ───────────────────────────────────────────────────────────
        p("metal", METAL, "Heavy metal", "Bombo firme y guitarras con filo; corrige el refuerzo de medios del original de Android", "Android",
            ls(85.0, 3.2), pk(320.0, -2.5, 0.9), pk(900.0, -0.8), pk(3400.0, 1.6, 0.9), hs(9000.0, 2.2)),
        p("thrash", METAL, "Thrash", "Palm mute seco, caja al frente y platillos sin arena", "",
            hp(30.0), pk(75.0, 3.0, 0.9), pk(280.0, -2.8, 0.9), pk(1800.0, 1.4, 0.8), pk(4300.0, 1.8, 1.2), pk(7000.0, -1.0, 2.0), hs(11000.0, 1.8)),
        p("death_metal", METAL, "Death metal", "Doble bombo separado del bajo: peso en 65 Hz, ataque en 5 kHz, sin barro", "",
            hp(28.0), pk(65.0, 4.0, 1.0), pk(260.0, -3.2, 0.9), pk(700.0, 0.8, 1.0), pk(3000.0, -0.8, 1.4), pk(5200.0, 2.4, 1.4), hs(11000.0, 1.5)),
        p("black_metal", METAL, "Black metal", "Engorda grabaciones delgadas y calma el siseo agudo", "",
            ls(110.0, 4.0), pk(450.0, 1.0, 0.8), pk(3200.0, -2.0, 1.0), pk(6500.0, -1.5, 1.2), hs(12000.0, -1.0)),
        p("doom", METAL, "Doom / stoner", "Muro grave y tibio, agudos en penumbra", "",
            ls(70.0, 4.5), pk(140.0, 1.0, 1.0), pk(350.0, -2.0, 1.0), pk(1200.0, 1.0, 0.9), hs(7000.0, -1.2)),
        p("metalcore", METAL, "Metalcore / djent", "Bajo ajustado, medios limpios y golpe digital", "",
            hp(32.0), pk(60.0, 3.5, 1.1), pk(300.0, -3.0, 0.8), pk(1500.0, 1.0, 1.0), pk(4800.0, 2.0, 1.2), hs(10000.0, 2.2)),

        // ── Géneros ─────────────────────────────────────────────────────────
        p("rock", GENEROS, "Rock", "Batería con pegada y guitarras presentes, sin el hueco del original", "Spotify · Winamp · Android",
            ls(85.0, 3.2), pk(350.0, -1.6), pk(2800.0, 1.4, 0.9), hs(9000.0, 2.0)),
        p("soft_rock", GENEROS, "Soft rock", "Voz y acústicas suaves, brillo contenido", "Winamp",
            ls(110.0, 2.0), pk(1500.0, 0.8, 0.8), pk(3500.0, -1.2), hs(11000.0, 1.5)),
        p("ska", GENEROS, "Ska / punk", "Bajo caminante y bronces adelante", "Winamp",
            pk(95.0, 2.2, 0.9), pk(300.0, -1.8), pk(1600.0, 1.5, 0.8), pk(4000.0, 1.2), hs(10000.0, 1.5)),
        p("en_vivo", GENEROS, "En vivo", "Ordena el retumbe del recinto y acerca la voz; hecho para conciertos", "Winamp",
            hp(35.0), pk(80.0, 1.8, 0.9), pk(230.0, -2.5, 0.9), pk(1700.0, 1.4, 0.8), pk(3300.0, 0.8), hs(10000.0, 2.0)),
        p("pop", GENEROS, "Pop", "Voz clara sin perder graves: el original los recortaba", "Spotify · Winamp · Android",
            ls(90.0, 2.0), pk(300.0, -1.0), pk(2600.0, 1.2, 0.8), hs(10000.0, 1.8)),
        p("electronica", GENEROS, "Electrónica", "Sub profundo y agudos abiertos", "Spotify",
            ls(60.0, 4.5), pk(250.0, -2.2, 1.0), pk(3000.0, 0.5), hs(9000.0, 2.5)),
        p("techno", GENEROS, "Techno", "Bombo al centro del pecho, hi-hats definidos", "Winamp",
            pk(58.0, 4.5, 0.9), pk(270.0, -2.8, 0.8), pk(900.0, -0.8), hs(8000.0, 2.4)),
        p("dance", GENEROS, "Dance / club", "Une los presets Dance y Club: bajo redondo y voz viva", "Spotify · Winamp · Android",
            ls(80.0, 4.2), pk(280.0, -2.0), pk(2200.0, 1.2, 0.9), hs(9500.0, 1.8)),
        p("hiphop", GENEROS, "Hip-hop", "808 con cuerpo y voz por delante", "Spotify · Android",
            ls(65.0, 5.2), pk(240.0, -2.2), pk(2800.0, 1.5, 0.9), hs(10000.0, 1.5)),
        p("rnb", GENEROS, "R&B / soul", "Bajo redondo, voz sedosa; baja a la mitad el refuerzo del original", "Spotify",
            ls(95.0, 4.0), pk(320.0, -1.5), pk(1800.0, 0.8, 0.8), pk(6500.0, -0.8, 1.5), hs(11000.0, 1.8)),
        p("reggae", GENEROS, "Reggae / dub", "Línea de bajo dominante y skank nítido", "Winamp",
            ls(90.0, 4.5), pk(420.0, -2.0, 0.9), pk(2500.0, 1.5, 0.9), hs(9000.0, 0.5)),
        p("latina", GENEROS, "Latina", "Percusión y bronces con aire, sin vaciar la voz", "Spotify",
            ls(85.0, 3.0), pk(280.0, -1.2), pk(3000.0, 0.8, 0.9), hs(8500.0, 2.4)),
        p("jazz", GENEROS, "Jazz", "Contrabajo cálido, platillos naturales", "Spotify · Android",
            ls(110.0, 1.8), pk(400.0, -0.8, 0.9), pk(2200.0, 0.8, 0.9), hs(9000.0, 1.3)),
        p("clasica", GENEROS, "Clásica", "Orquesta con respiración; casi sin tocar los timbres", "Spotify · Winamp · Android",
            ls(100.0, 1.2), pk(3000.0, -0.6, 0.8), hs(9000.0, 1.3)),
        p("acustica", GENEROS, "Acústica", "Cuerdas y madera con detalle, sin golpe de caja", "Spotify",
            ls(110.0, 1.5), pk(220.0, -1.5, 1.2), pk(2500.0, 1.0, 0.9), pk(5000.0, 1.0), hs(10000.0, 1.8)),
        p("folk", GENEROS, "Folk", "Voz íntima y guitarra seca", "Android",
            ls(120.0, 1.2), pk(260.0, -1.2), pk(1500.0, 1.0, 0.8), hs(9000.0, 0.8)),
        p("piano", GENEROS, "Piano", "Ataque de martillo claro y registro bajo sin nube", "Spotify",
            ls(100.0, 1.2), pk(300.0, -1.5), pk(2000.0, 1.0, 0.8), pk(5000.0, 1.4, 0.9), hs(11000.0, 1.0)),
        p("lounge", GENEROS, "Lounge", "Medios envolventes para sonar de fondo", "Spotify",
            ls(80.0, -1.5), pk(700.0, 1.5, 0.6), pk(3500.0, -1.0), hs(9000.0, 0.5)),

        // ── Graves y agudos ─────────────────────────────────────────────────
        p("bass_boost", GRAVES, "Bass Boost", "Más bajo, no más barro: compensa en 260 Hz", "Spotify · Winamp",
            ls(100.0, 6.8), pk(270.0, -2.2, 0.9)),
        p("bass_extremo", GRAVES, "Bass Extremo", "Sub al límite con medios limpios; baja volumen general para no saturar", "",
            ls(95.0, 7.5), pk(48.0, 1.8, 1.1), pk(290.0, -2.8, 0.8)),
        p("deep", GRAVES, "Profundo", "Graves largos y agudos suaves", "Spotify",
            ls(75.0, 4.8), pk(300.0, -1.2), hs(6000.0, -2.0, 0.6)),
        p("bass_reducer", GRAVES, "Menos graves", "Para salas con retumbe o parlantes en rincón", "Spotify",
            ls(120.0, -6.0)),
        p("agudos_mas", GRAVES, "Más agudos", "Abre audífonos opacos sin subir la zona de siseo", "Spotify · Winamp",
            pk(6800.0, -0.8, 2.0), hs(7000.0, 4.0, 0.6)),
        p("agudos_menos", GRAVES, "Menos agudos", "Calma grabaciones chillonas", "Spotify",
            pk(3500.0, -1.0, 0.8), hs(6500.0, -4.5, 0.6)),

        // ── Voz ─────────────────────────────────────────────────────────────
        p("voces", VOZ, "Voces", "Pone la voz al frente limpiando bajo ella", "Spotify",
            hp(75.0), pk(280.0, -1.8), pk(1300.0, 1.0, 0.8), pk(3000.0, 2.0, 0.9), pk(7000.0, -1.0, 2.0)),
        p("podcast", VOZ, "Podcast", "Voz hablada sin retumbo y con la S controlada", "Spotify",
            hp(90.0), pk(200.0, -2.0), pk(3000.0, 2.5, 0.9), pk(6800.0, -2.5, 2.0)),

        // ── Situación ───────────────────────────────────────────────────────
        p("ruta", SITUACION, "Ruta (auto)", "Compensa rodado y motor, que tapan bajo 200 Hz", "",
            ls(80.0, 5.0), pk(250.0, -1.2), pk(2500.0, 2.0, 0.8), hs(8000.0, 2.8)),
        p("audifonos", SITUACION, "Audífonos genéricos", "Baja los dos picos típicos de audífonos económicos", "Winamp",
            ls(90.0, 2.8), pk(3000.0, -1.5), pk(8000.0, -2.0, 2.0)),
        p("parlante_pequeno", SITUACION, "Parlante pequeño", "Quita el sub que el cono no mueve y refuerza 160 Hz; el original hacía lo contrario", "Spotify",
            hp(75.0, 0.9), pk(160.0, 3.2, 0.8), pk(500.0, -1.0), pk(3000.0, 1.5, 0.9), hs(9000.0, 2.0)),
        p("cine", SITUACION, "Cine", "Efectos con peso y diálogo entendible", "",
            ls(70.0, 4.2), pk(300.0, -1.5), pk(2500.0, 1.8, 0.8), hs(9000.0, 1.8)),
        p("nocturno", SITUACION, "Nocturno", "Volumen bajo sin despertar a nadie", "Apple",
            ls(110.0, 2.5), pk(45.0, -3.0, 0.9), pk(2200.0, 0.8, 0.8), hs(8000.0, -2.0)),
        p("loudness", SITUACION, "Loudness", "Curva clásica de loudness, ya sin el pico de 8 kHz del original", "Spotify",
            ls(95.0, 5.5), pk(300.0, -1.5), pk(3000.0, -1.0, 0.8), hs(9000.0, 3.0)),
        p("claridad", SITUACION, "Claridad", "Despeja 300 Hz y define consonantes", "",
            pk(300.0, -2.2, 0.9), pk(3800.0, 2.0, 0.9), hs(10000.0, 2.0)),
        p("gran_salon", SITUACION, "Gran salón", "Para recintos con eco: menos retumbe, más inteligibilidad", "Winamp",
            hp(45.0), pk(125.0, -2.5, 0.8), pk(400.0, -1.5, 0.8), pk(2500.0, 2.0, 0.8), hs(8000.0, 1.5)),

        // ── Estudio ─────────────────────────────────────────────────────────
        p("estudio_referencia", ESTUDIO, "Referencia de estudio", "Plana con corte subsónico a 22 Hz", "", hp(22.0)),
        p("bbc_dip", ESTUDIO, "BBC Dip", "Hueco suave en 2,5 kHz para escuchar horas sin fatiga", "", pk(2500.0, -3.0, 0.8)),
        p("harman_sala", ESTUDIO, "Harman · parlantes", "Objetivo tipo Harman en sala: graves con cuerpo, agudos en descenso", "",
            ls(105.0, 5.0), hs(2500.0, -2.0, 0.5)),
        p("harman_over_ear", ESTUDIO, "Harman · over-ear", "+6 dB bajo 105 Hz y −1,4 dB sobre 2,5 kHz, para audífonos neutros", "",
            ls(105.0, 6.0), hs(2500.0, -1.4)),
        p("harman_in_ear", ESTUDIO, "Harman · in-ear", "Como el anterior, con sub extra para intrauriculares neutros", "",
            ls(105.0, 5.6), pk(45.0, 0.8, 0.7), pk(200.0, -0.8), hs(2500.0, -1.4)),
        p("mezcla_translation", ESTUDIO, "Prueba de radio", "Solo 400 Hz–6 kHz: revisa si una mezcla se sostiene en parlante chico", "",
            hp(400.0, 0.9), lp(6000.0, 0.8)),
        p("master_aire", ESTUDIO, "Mastering · aire", "Aire sobre 12 kHz con subsónico limpio", "",
            hp(25.0), pk(250.0, -1.0, 0.8), hs(12000.0, 2.5, 0.6)),

        // ── Hi-Fi ───────────────────────────────────────────────────────────
        p("hires_aire", HIFI, "Hi-Res · aire", "Extensión suave de 10 a 16 kHz", "", hs(10000.0, 2.0, 0.6), pk(16000.0, 1.5, 0.7)),
        p("audiofilo_tilt", HIFI, "Audiófilo · cálido", "Inclinación leve: más cuerpo, menos filo", "",
            ls(150.0, 1.5, 0.5), hs(5000.0, -1.5, 0.5)),
        p("iso226_bajo_volumen", HIFI, "Bajo volumen (ISO 226)", "Devuelve los graves que el oído pierde a volumen bajo", "",
            ls(95.0, 5.8, 0.6), pk(300.0, -0.8), pk(3500.0, -1.0, 0.8), hs(10000.0, 2.5)),

        // ── Clásicos 2.5 ────────────────────────────────────────────────────
        p("v25_rock", CLASICOS, "Rock 2.5", "Pegada en medios y presencia", "", ls(80.0, 3.0), pk(400.0, -1.5), pk(3500.0, 2.0), hs(10000.0, 2.0)),
        p("v25_metal", CLASICOS, "Metal 2.5", "Graves firmes, medios recortados, ataque y brillo", "", ls(80.0, 3.0), pk(400.0, -3.0), pk(3500.0, 2.5), hs(8000.0, 3.0)),
        p("v25_electronica", CLASICOS, "Electrónica 2.5", "Sub potente, agudos abiertos", "", ls(60.0, 4.5), pk(250.0, -2.0, 1.2), hs(9000.0, 2.5)),
        p("v25_hiphop", CLASICOS, "Hip-hop 2.5", "Bombo profundo y voz adelante", "", ls(70.0, 5.5), pk(250.0, -1.5), pk(3000.0, 1.5), hs(10000.0, 1.5)),
        p("v25_bass_boost", CLASICOS, "Bass Boost 2.5", "Realce de graves con cuerpo", "", ls(110.0, 7.0)),
        p("v25_bass_extremo", CLASICOS, "Bass Extremo 2.5", "Sub y graves muy potentes, medios limpios", "", ls(120.0, 8.0), pk(50.0, 2.5), pk(300.0, -2.0)),
        p("v25_ruta", CLASICOS, "Ruta 2.5", "Compensa ruido de rodado y motor", "", ls(80.0, 5.0), pk(250.0, -1.0), pk(2500.0, 2.0, 0.9), hs(8000.0, 3.0)),
        p("v25_loudness", CLASICOS, "Loudness 2.5", "Graves y agudos compensados", "", ls(100.0, 5.0), pk(3000.0, -1.0, 0.8), hs(8000.0, 4.0)),
    )

    /** Los que se ofrecen primero en pantalla y en la notificación. */
    val QUICK = listOf("thrash", "metal", "death_metal", "rock", "en_vivo", "bass_boost", "voces", "plano")

    val categories: List<String> = all.map { it.category }.distinct()

    private val index = all.associateBy { it.id }

    fun byId(id: String): Preset? = index[id]
}
