package cl.nexus.eq.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import cl.nexus.eq.autoeq.AutoEqParser
import cl.nexus.eq.dsp.DacConfig
import cl.nexus.eq.player.PlayerEngine
import cl.nexus.eq.presets.CustomPresetStore
import cl.nexus.eq.presets.KeyValueStore
import cl.nexus.eq.presets.Preset
import cl.nexus.eq.system.Dynamics
import cl.nexus.eq.system.SoundEngine
import cl.nexus.eq.system.SystemEqBridge
import cl.nexus.eq.system.SystemEqService

@UnstableApi
class EqViewModel(app: Application) : AndroidViewModel(app) {
    val engine = PlayerEngine(app)
    private val sp = app.getSharedPreferences(SystemEqService.PREFS, Context.MODE_PRIVATE)
    private val customStore = CustomPresetStore(object : KeyValueStore {
        override fun getString(k: String) = sp.getString(k, null)
        override fun putString(k: String, v: String) = sp.edit().putString(k, v).apply()
    })

    var s by mutableStateOf(EqSettings.fromJson(sp.getString(EqSettings.KEY, null))); private set
    /** Mientras se mantiene presionado COMPARAR suena el original. */
    var comparing by mutableStateOf(false); private set
    var message by mutableStateOf<String?>(null); private set
    var customPresets by mutableStateOf(customStore.list()); private set

    init {
        engine.setDac(s.dac)
        push()
    }

    private fun set(n: EqSettings) {
        s = n
        sp.edit().putString(EqSettings.KEY, n.toJson()).apply()
        push()
    }

    private fun push() {
        val snd = s.sound(comparing)
        SystemEqBridge.update(snd, s.space * 10, s.bassBoost * 10)
        val plan = SoundEngine.plan(snd, SystemEqBridge.attenuationDb)
        engine.hires.setChain(plan.filters, plan.inputGainDb)
    }

    fun totalDb(): Double = SoundEngine.plan(s.sound(), SystemEqBridge.attenuationDb).inputGainDb

    fun compare(on: Boolean) { if (comparing != on) { comparing = on; push() } }

    /** Elegir un preset parte limpio: suma cero de tono y bandas, para que suene como fue diseñado. */
    fun selectPreset(p: Preset) = set(s.copy(presetId = p.id, presetName = p.name, base = p.filters, autoPreamp = true, bands = List(10) { 0.0 }, bass = 0.0, mid = 0.0, treble = 0.0))

    fun setBand(i: Int, v: Double) = set(s.copy(bands = s.bands.toMutableList().also { it[i] = snapTone(v) }))
    fun resetBands() = set(s.copy(bands = List(10) { 0.0 }))
    fun setBass(db: Double) = set(s.copy(bass = snapTone(db)))
    fun setMid(db: Double) = set(s.copy(mid = snapTone(db)))
    fun setTreble(db: Double) = set(s.copy(treble = snapTone(db)))
    fun setAmp(db: Double) = set(s.copy(amp = snapAmp(db)))
    fun setSpace(p: Int) = set(s.copy(space = p.coerceIn(0, 100)))
    fun setBassBoost(p: Int) = set(s.copy(bassBoost = p.coerceIn(0, 100)))
    fun setDynamics(d: Dynamics) = set(s.copy(dynamics = d))
    fun setAdaptive(on: Boolean) = set(s.copy(adaptive = on))

    fun setDac(c: DacConfig) { set(s.copy(dac = c)); engine.setDac(c) }

    fun saveCurrentAsPreset(name: String): Boolean = try {
        val p = customStore.save(name, s.chain())
        customPresets = customStore.list()
        selectPreset(p)
        true
    } catch (e: IllegalArgumentException) {
        message = e.message
        false
    }

    fun deleteCustom(id: String) { customStore.delete(id); customPresets = customStore.list() }

    fun importAutoEq(text: String) {
        runCatching { AutoEqParser.parse(text) }
            .onSuccess { p ->
                set(s.copy(presetId = "autoeq", presetName = "AutoEq", base = p.filters.take(EqSettings.MAX_FILTERS), manualPreamp = p.preampDb ?: 0.0, autoPreamp = p.preampDb == null))
                message = "Calibración cargada: ${p.filters.size} filtros"
            }
            .onFailure { message = it.message ?: "No se pudo leer el archivo" }
    }

    /** Reproduce una lista de archivos locales (anterior/siguiente funcionan dentro de la lista). */
    fun playFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val pl = engine.player
        pl.setMediaItems(uris.map { MediaItem.fromUri(it) })
        pl.prepare()
        pl.play()
    }

    override fun onCleared() { engine.release(); super.onCleared() }
}
