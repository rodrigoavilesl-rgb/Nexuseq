package cl.nexus.eq.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import cl.nexus.eq.autoeq.AutoEqParser
import cl.nexus.eq.dsp.EqMath
import cl.nexus.eq.dsp.FilterSpec
import cl.nexus.eq.player.PlayerEngine
import cl.nexus.eq.presets.CustomPresetStore
import cl.nexus.eq.presets.KeyValueStore
import cl.nexus.eq.presets.Preset
import cl.nexus.eq.presets.Presets
import cl.nexus.eq.system.SystemEqBridge

@UnstableApi
class EqViewModel(app: Application) : AndroidViewModel(app) {
    val engine = PlayerEngine(app)

    private val customStore = CustomPresetStore(object : KeyValueStore {
        private val sp = app.getSharedPreferences("nexus_eq", Context.MODE_PRIVATE)
        override fun getString(k: String) = sp.getString(k, null)
        override fun putString(k: String, v: String) = sp.edit().putString(k, v).apply()
    })

    var presetId by mutableStateOf("plano"); private set
    var baseFilters by mutableStateOf<List<FilterSpec>>(emptyList()); private set
    val bandGains = mutableStateListOf<Double>().apply { repeat(10) { add(0.0) } }
    var bassDb by mutableStateOf(0.0); private set
    var midDb by mutableStateOf(0.0); private set
    var trebleDb by mutableStateOf(0.0); private set
    var autoPreamp by mutableStateOf(true); private set
    var manualPreampDb by mutableStateOf(0.0); private set
    var ampDb by mutableStateOf(0.0); private set
    var spacePct by mutableStateOf(0); private set
    var bassBoostPct by mutableStateOf(0); private set
    var importMessage by mutableStateOf<String?>(null); private set
    var customPresets by mutableStateOf(customStore.list()); private set

    /** Cadena completa: filtros del preset/AutoEQ + 10 bandas, máximo [MAX_FILTERS]. */
    fun chain(): List<FilterSpec> = buildChain(baseFilters, bandGains.toDoubleArray(), MAX_FILTERS, toneFilters(bassDb, midDb, trebleDb))

    fun preampDb(): Double = if (autoPreamp) EqMath.autoPreampDb(chain(), EqMath.DEFAULT_FS) else manualPreampDb

    fun totalDb(): Double = totalGainDb(preampDb(), ampDb)

    fun selectPreset(p: Preset) {
        presetId = p.id
        baseFilters = p.filters
        apply()
    }

    fun setBand(index: Int, value: Double) {
        bandGains[index] = value
        apply()
    }

    fun setBass(db: Double) { bassDb = snapTone(db); apply() }
    fun setMid(db: Double) { midDb = snapTone(db); apply() }
    fun setTreble(db: Double) { trebleDb = snapTone(db); apply() }

    fun resetTone() {
        bassDb = 0.0; midDb = 0.0; trebleDb = 0.0
        apply()
    }

    fun resetBands() {
        for (i in bandGains.indices) bandGains[i] = 0.0
        apply()
    }

    fun changeAutoPreamp(on: Boolean) {
        autoPreamp = on
        apply()
    }

    fun setManualPreamp(db: Double) {
        manualPreampDb = db
        apply()
    }

    fun setSpace(pct: Int) { spacePct = pct.coerceIn(0, 100); pushEffects() }

    fun setBassBoost(pct: Int) { bassBoostPct = pct.coerceIn(0, 100); pushEffects() }

    private fun pushEffects() = SystemEqBridge.updateEffects(spacePct * 10, bassBoostPct * 10)

    /** Un toque: graves con cuerpo, brillo, amplificador y efecto estéreo al máximo. */
    fun partyMode() {
        Presets.byId("bass_boost")?.let { selectPreset(it) }
        bassDb = 3.0; trebleDb = 2.0
        ampDb = snapAmp(4.0)
        spacePct = 100; bassBoostPct = 60
        pushEffects()
        apply()
    }

    fun setAmp(db: Double) {
        ampDb = snapAmp(db)
        apply()
    }

    fun saveCurrentAsPreset(name: String): Boolean = try {
        val p = customStore.save(name, chain())
        customPresets = customStore.list()
        presetId = p.id
        baseFilters = p.filters
        resetBandsSilently()
        bassDb = 0.0; midDb = 0.0; trebleDb = 0.0
        apply()
        true
    } catch (e: IllegalArgumentException) {
        importMessage = e.message
        false
    }

    fun deleteCustom(id: String) {
        customStore.delete(id)
        customPresets = customStore.list()
    }

    fun importAutoEq(text: String) {
        runCatching { AutoEqParser.parse(text) }
            .onSuccess { p ->
                baseFilters = p.filters
                presetId = "autoeq"
                p.preampDb?.let { manualPreampDb = it; autoPreamp = false }
                importMessage = "AutoEq importado: ${p.filters.size} filtros"
                apply()
            }
            .onFailure { importMessage = it.message ?: "No se pudo leer el archivo" }
    }

    /** Reproduce una lista de archivos locales (anterior/siguiente funcionan dentro de la lista). */
    fun playFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val pl = engine.player
        pl.setMediaItems(uris.map { MediaItem.fromUri(it) })
        pl.prepare()
        pl.play()
    }

    private fun resetBandsSilently() {
        for (i in bandGains.indices) bandGains[i] = 0.0
    }

    private fun apply() {
        val chain = chain()
        val pre = preampDb()
        engine.eq.setChain(chain, totalGainDb(pre, ampDb))
        SystemEqBridge.update(chain, pre, ampDb)
    }

    override fun onCleared() {
        engine.release()
        super.onCleared()
    }

    companion object {
        const val MAX_FILTERS = 20
        fun allPresets(custom: List<Preset>): List<Preset> = Presets.all + custom
    }
}
