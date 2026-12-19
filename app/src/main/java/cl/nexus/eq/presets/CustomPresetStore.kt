package cl.nexus.eq.presets

import cl.nexus.eq.dsp.FilterSpec
import cl.nexus.eq.dsp.FilterType
import org.json.JSONArray
import org.json.JSONObject

/** Almacén mínimo clave/valor (SharedPreferences en la app, memoria en tests). */
interface KeyValueStore {
    fun getString(k: String): String?
    fun putString(k: String, v: String)
}

/** Presets propios del usuario, persistidos como JSON. */
class CustomPresetStore(private val kv: KeyValueStore) {
    fun list(): List<Preset> = runCatching {
        val arr = JSONArray(kv.getString(KEY) ?: return emptyList())
        List(arr.length()) { i -> decode(arr.getJSONObject(i)) }
    }.getOrDefault(emptyList())

    fun save(name: String, filters: List<FilterSpec>): Preset {
        val clean = name.trim()
        require(clean.isNotEmpty()) { "El preset necesita un nombre" }
        val p = Preset(
            id = "custom_" + slug(clean),
            name = clean,
            description = "Preset propio",
            filters = filters.take(MAX_FILTERS),
            category = CATEGORY,
        )
        write(list().filter { it.id != p.id } + p)
        return p
    }

    fun delete(id: String) = write(list().filter { it.id != id })

    private fun write(presets: List<Preset>) {
        val arr = JSONArray()
        presets.forEach { arr.put(encode(it)) }
        kv.putString(KEY, arr.toString())
    }

    private fun slug(s: String) = s.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifEmpty { "preset" }

    private fun encode(p: Preset) = JSONObject()
        .put("id", p.id).put("name", p.name)
        .put("filters", JSONArray().also { a ->
            p.filters.forEach {
                a.put(JSONObject().put("type", it.type.name).put("freq", it.freq).put("gain", it.gainDb).put("q", it.q))
            }
        })

    private fun decode(o: JSONObject): Preset {
        val fa = o.getJSONArray("filters")
        val filters = List(fa.length()) { i ->
            val f = fa.getJSONObject(i)
            FilterSpec(FilterType.valueOf(f.getString("type")), f.getDouble("freq"), f.getDouble("gain"), f.getDouble("q"))
        }
        return Preset(o.getString("id"), o.getString("name"), "Preset propio", filters, CATEGORY)
    }

    companion object {
        private const val KEY = "custom_presets"
        private const val CATEGORY = "Mis presets"
        private const val MAX_FILTERS = 20

        /** Ids de la v2.0.0 que cambiaron de nombre. */
        fun migrateId(old: String): String = if (old == "graves") "bass_boost" else old
    }
}
