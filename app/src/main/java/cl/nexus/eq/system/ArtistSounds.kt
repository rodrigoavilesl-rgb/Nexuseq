package cl.nexus.eq.system

import cl.nexus.eq.presets.KeyValueStore
import cl.nexus.eq.ui.EqSettings
import org.json.JSONObject

/** Sonido fijo por artista: solo guarda el preset; tono, fuerza y correcciones siguen siendo los del parlante. */
class ArtistSounds(private val kv: KeyValueStore) {
    private val map = LinkedHashMap<String, EqSettings>()

    init {
        runCatching { JSONObject(kv.getString(KEY) ?: "{}") }.getOrDefault(JSONObject()).let { o -> for (k in o.keys()) map[k] = EqSettings.fromJson(o.optString(k)) }
    }

    private fun id(artist: String) = artist.trim().lowercase()
    fun has(artist: String?) = artist != null && map.containsKey(id(artist))

    fun put(artist: String, s: EqSettings) {
        if (id(artist).isEmpty()) return
        map.remove(id(artist)); map[id(artist)] = EqSettings(presetId = s.presetId, presetName = s.presetName, base = s.base)
        while (map.size > MAX) map.remove(map.keys.first())
        save()
    }

    fun remove(artist: String) { map.remove(id(artist)); save() }

    /** [s] con el preset del artista puesto encima, o tal cual si no tiene uno. */
    fun over(s: EqSettings, artist: String?): EqSettings = artist?.let { map[id(it)] }?.let { s.withPreset(it) } ?: s

    private fun save() = kv.putString(KEY, JSONObject().also { o -> for ((k, v) in map) o.put(k, v.toJson()) }.toString())

    companion object { const val MAX = 300; private const val KEY = "artist_sounds" }
}

fun EqSettings.withPreset(p: EqSettings) = copy(presetId = p.presetId, presetName = p.presetName, base = p.base)
