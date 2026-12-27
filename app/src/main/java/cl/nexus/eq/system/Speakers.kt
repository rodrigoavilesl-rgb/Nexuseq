package cl.nexus.eq.system

import cl.nexus.eq.dsp.FilterSpec
import cl.nexus.eq.dsp.FilterType
import cl.nexus.eq.presets.KeyValueStore
import cl.nexus.eq.presets.Presets
import cl.nexus.eq.ui.EqSettings
import org.json.JSONArray
import org.json.JSONObject

enum class RouteKind(val label: String) { BLUETOOTH("Bluetooth"), WIRED("Cable"), USB("USB"), PHONE("Parlante del teléfono") }

/** Por dónde está saliendo el sonido ahora. */
data class Route(val kind: RouteKind, val name: String) { val id get() = "${kind.name}:$name" }

/** Un parlante conocido, con su sonido propio. */
data class Speaker(
    val id: String,
    val name: String,
    val kind: RouteKind,
    /** Frecuencia más grave que el parlante reproduce con decencia. */
    val floorHz: Double = 60.0,
    val guard: Boolean = false,
    val calibration: List<FilterSpec> = emptyList(),
    val calibrated: Boolean = true,
    val settings: EqSettings = EqSettings(),
    /** Limpieza de graves, 0..4. Se sube cuando el parlante satura. */
    val clean: Int = 0,
) {
    /** Correcciones del parlante, aparte del preset: calibración medida y protección de graves. */
    fun fixes(): List<FilterSpec> = (if (calibrated) calibration else emptyList()) + if (guard) guardFilters(floorHz) else emptyList()
}

/**
 * Corte Butterworth de 24 dB/octava un poco bajo el piso del parlante: no toca lo que sí suena (−0,7 dB en el piso)
 * y quita lo que solo mueve el cono, come amplificador y distorsiona.
 */
fun guardFilters(floorHz: Double): List<FilterSpec> {
    val fc = floorHz * 0.8
    return listOf(FilterSpec(FilterType.HIGHPASS, fc, 0.0, 0.5412), FilterSpec(FilterType.HIGHPASS, fc, 0.0, 1.3066))
}

/** Punto de partida según el nombre Bluetooth. Los pisos vienen de fichas de fabricante o tienda: son referenciales. */
data class Hint(val floorHz: Double, val presetId: String, val clean: Int = 0)

fun hintFor(name: String): Hint? {
    val n = name.lowercase().replace(Regex("[^a-z0-9]"), "")
    return when {
        "mifa" in n -> Hint(60.0, "thrash")
        "bass400" in n -> Hint(50.0, "death_metal", 1)
        "powerboost" in n -> Hint(50.0, "rock", 1)
        "hypebass" in n -> Hint(110.0, "rock", 1)
        "rockwood" in n -> Hint(100.0, "rock", 1)
        "blik" in n -> blikModel(n)
        "a789" in n -> null // radio del auto: depende de los parlantes y filtros del vehículo
        "aiwa" in n || "aws" in n -> Hint(80.0, "rock")
        "zealot" in n -> Hint(90.0, "parlante_pequeno")
        else -> null
    }
}

/**
 * Modelos Blik del catálogo (Mercado Libre, Falabella, Jumbo, Ripley, Lider), según el nombre Bluetooth normalizado.
 * Los pisos son provisionales: se ajustan con la medición de los BassGo, no con fichas del fabricante.
 */
private fun blikModel(n: String): Hint = when {
    "bassone" in n || "bassgo" in n || "cube" in n || "live" in n -> Hint(80.0, "parlante_pequeno", 1)
    "powerbass" in n || "moonlight" in n -> Hint(55.0, "rock", 1)
    "revo" in n || "lightup" in n || "screamer" in n || "voice" in n -> Hint(100.0, "parlante_pequeno", 0)
    "bookshelf" in n || "fidelity" in n -> Hint(70.0, "rock", 0)
    else -> Hint(80.0, "rock", 1)
}

/**
 * Diagnóstico corto de la salida: cómo está sonando ahora y qué revisar si no suena.
 * Sin dependencias de Android, para probarlo en JVM.
 */
fun linkNote(s: Speaker): String = when (s.kind) {
    RouteKind.PHONE -> "Sonando por el teléfono. Conecta un parlante Bluetooth para usar su sonido."
    RouteKind.WIRED -> "Sonando por cable o audífonos. Los perfiles de parlante no se aplican aquí."
    RouteKind.USB -> "Sonando por USB. Si no suena, revisa que sea la salida activa en el teléfono."
    RouteKind.BLUETOOTH ->
        if (hintFor(s.name) != null) "Parlante conocido: partió con su perfil. Si no suena, revisa el volumen del teléfono y que sea la salida activa."
        else "Parlante nuevo: partió con sonido neutro. Si no suena, revisa que sea la salida activa en el teléfono."
}

/** Libreta de parlantes: recuerda el sonido de cada uno y elige cuál corresponde. Sin dependencias de Android. */
class SpeakerBook(private val kv: KeyValueStore) {
    private val map = LinkedHashMap<String, Speaker>()
    var current: Speaker; private set

    init {
        runCatching { JSONArray(kv.getString(KEY) ?: "[]") }.getOrDefault(JSONArray()).let { a ->
            for (i in 0 until a.length()) runCatching { decode(a.getJSONObject(i)) }.getOrNull()?.let { map[it.id] = it }
        }
        val last = kv.getString(KEY_LAST)
        current = map[last] ?: Speaker(PHONE_ID, "Este teléfono", RouteKind.PHONE, 150.0, settings = EqSettings.fromJson(kv.getString(EqSettings.KEY)))
        map[current.id] = current
    }

    fun all(): List<Speaker> = map.values.toList()

    /** Cambia al parlante de [r]. Devuelve true si es la primera vez que se ve. */
    fun arrive(r: Route): Boolean {
        val id = if (r.kind == RouteKind.PHONE) PHONE_ID else r.id
        if (id == current.id) return false
        val known = map[id]
        current = known ?: create(id, r)
        save()
        return known == null
    }

    private fun create(id: String, r: Route): Speaker {
        val h = if (r.kind == RouteKind.BLUETOOTH) hintFor(r.name) else null
        val p = h?.let { Presets.byId(it.presetId) }
        // Sin pista conserva el último ajuste, pero sin refuerzos que otro parlante quizá no aguante.
        val s = if (p != null) EqSettings(presetId = p.id, presetName = p.name, base = p.filters, dac = current.settings.dac)
        else current.settings.copy(amp = 0.0, bassBoost = 0, space = 0)
        return Speaker(id, r.name, r.kind, h?.floorHz ?: 60.0, guard = h != null, settings = s, clean = h?.clean ?: 0)
    }

    fun update(s: Speaker) { current = s; save() }

    fun forget(id: String) { if (id != current.id) { map.remove(id); save() } }

    private fun save() {
        map[current.id] = current
        kv.putString(KEY, JSONArray().also { a -> map.values.forEach { a.put(encode(it)) } }.toString())
        kv.putString(KEY_LAST, current.id)
    }

    private fun encode(s: Speaker) = JSONObject().put("id", s.id).put("name", s.name).put("kind", s.kind.name).put("floor", s.floorHz)
        .put("guard", s.guard).put("calibrated", s.calibrated).put("clean", s.clean).put("settings", s.settings.toJson())
        .put("cal", JSONArray().also { a -> s.calibration.forEach { a.put(JSONObject().put("f", it.freq).put("g", it.gainDb).put("q", it.q)) } })

    private fun decode(o: JSONObject): Speaker {
        val c = o.optJSONArray("cal") ?: JSONArray()
        return Speaker(
            o.getString("id"), o.getString("name"), RouteKind.valueOf(o.getString("kind")), o.optDouble("floor", 60.0).coerceIn(FLOOR_MIN, FLOOR_MAX),
            o.optBoolean("guard"), List(c.length()) { i -> c.getJSONObject(i).let { FilterSpec(FilterType.PEAKING, it.getDouble("f"), it.getDouble("g"), it.getDouble("q")) } },
            o.optBoolean("calibrated", true), EqSettings.fromJson(o.optString("settings")),
            // Los guardados por versiones anteriores a la 5.0 parten con la limpieza que sugiere su modelo.
            o.optInt("clean", hintFor(o.getString("name"))?.clean ?: 0).coerceIn(0, SoundEngine.MAX_CLEAN),
        )
    }

    companion object {
        const val PHONE_ID = "PHONE"
        const val FLOOR_MIN = 40.0
        const val FLOOR_MAX = 200.0
        private const val KEY = "speakers_v31"
        private const val KEY_LAST = "speaker_last"
    }
}
