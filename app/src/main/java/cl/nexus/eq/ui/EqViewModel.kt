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
import cl.nexus.eq.calib.CalibMath
import cl.nexus.eq.calib.Calibrator
import cl.nexus.eq.calib.Take
import cl.nexus.eq.fx.Cue
import cl.nexus.eq.fx.ShipSounds
import cl.nexus.eq.system.Dynamics
import cl.nexus.eq.system.EngineCheck
import cl.nexus.eq.system.RouteKind
import cl.nexus.eq.system.SoundRepo
import cl.nexus.eq.system.Speaker
import cl.nexus.eq.system.SpeakerBook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import androidx.lifecycle.viewModelScope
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

    var s by mutableStateOf(EqSettings()); private set
    var speaker by mutableStateOf(Speaker("", "", RouteKind.PHONE)); private set
    var speakers by mutableStateOf<List<Speaker>>(emptyList()); private set
    /** Parlante estrenado hace un momento: se le cargó un punto de partida. */
    var fresh by mutableStateOf<String?>(null); private set
    /** Mientras se mantiene presionado COMPARAR suena el original. */
    var comparing by mutableStateOf(false); private set
    var message by mutableStateOf<String?>(null); private set
    /** Artista que suena en Spotify, y si tiene su propio sonido. */
    var artist by mutableStateOf<String?>(null); private set
    var byArtist by mutableStateOf(false); private set
    fun pinArtist(on: Boolean) = SoundRepo.pinArtist(on)
    var stage by mutableStateOf(0); private set
    var igniting by mutableStateOf(false); private set
    private var ignition: Job? = null
    var customPresets by mutableStateOf(customStore.list()); private set

    // Antes de init: pull() ya los usa.
    var calib by mutableStateOf(CalibUi()); private set
    private var calibJob: Job? = null
    private val calibrator = Calibrator(app)
    private val fx = ShipSounds()
    var fxOn by mutableStateOf(sp.getBoolean("fx", true)); private set
    fun setFx(on: Boolean) { fxOn = on; fx.enabled = on; sp.edit().putBoolean("fx", on).apply(); if (on) fx.play(Cue.SOUND) }

    private val sync: () -> Unit = { pull() }

    init {
        SoundRepo.init(app)
        SoundRepo.addListener(sync)
        fx.enabled = fxOn
        pull()
    }

    /** El repositorio manda: aquí solo se refleja en pantalla y en el reproductor propio. */
    private fun pull() {
        if (speaker.id != SoundRepo.speaker.id) { calibJob?.cancel(); calib = CalibUi() }
        speaker = SoundRepo.speaker; s = SoundRepo.settings; artist = SoundRepo.artist; byArtist = SoundRepo.byArtist; speakers = SoundRepo.speakers
        comparing = SoundRepo.bypass; stage = SoundRepo.stage; fresh = SoundRepo.fresh
        engine.setDac(s.dac)
        val plan = SoundEngine.plan(SoundRepo.sound(), SystemEqBridge.attenuationDb)
        engine.hires.setChain(plan.filters, plan.inputGainDb)
    }

    private fun set(n: EqSettings) = SoundRepo.edit { n }

    fun totalDb(): Double = SoundEngine.plan(s.sound(extra = speaker.fixes(), clean = speaker.clean), SystemEqBridge.attenuationDb).inputGainDb

    fun compare(on: Boolean) = SoundRepo.compare(on)

    /** Zumbido que sube mientras se mantiene la tecla de encendido. */
    fun charge(on: Boolean) { if (on) fx.play(Cue.CHARGE) else fx.stop(Cue.CHARGE) }

    /** Enciende los sistemas en orden; cada paso se oye antes de pasar al siguiente. */
    fun ignite() {
        if (igniting || SoundRepo.powered) return
        igniting = true
        ignition = viewModelScope.launch {
            try { for (n in 1..SoundRepo.FULL) { SoundRepo.toStage(n); fx.play(CUES[n - 1]); delay(STEP_MS) } } finally { igniting = false }
        }
    }

    fun shutDown() { ignition?.cancel(); SoundRepo.toStage(0); fx.play(Cue.SHUTDOWN) }

    // ── Parlante ──
    fun setClean(n: Int) = SoundRepo.editSpeaker { it.copy(clean = n.coerceIn(0, SoundEngine.MAX_CLEAN)) }

    /** Modo fiesta de la 2.5, ahora con su nivel descontado. Un segundo toque lo quita. */
    val party: Boolean get() = s.bassBoost == 60 && s.space == 60 && s.amp == 3.0
    fun setParty(on: Boolean) = set(if (on) s.copy(bassBoost = 60, space = 60, amp = 3.0) else s.copy(bassBoost = 0, space = 0, amp = 0.0))

    /** Versiones viejas instaladas: se enganchan a la misma música. */
    val rivals: List<String> = listOf("cl.nexus.eq.v2", "cl.nexus.eq").filter { runCatching { app.packageManager.getPackageInfo(it, 0) }.isSuccess }
    fun setGuard(on: Boolean) = SoundRepo.editSpeaker { it.copy(guard = on) }
    fun setFloor(hz: Double) = SoundRepo.editSpeaker { it.copy(floorHz = ((hz / 5).roundToInt() * 5.0).coerceIn(SpeakerBook.FLOOR_MIN, SpeakerBook.FLOOR_MAX)) }
    fun useCalibration(on: Boolean) = SoundRepo.editSpeaker { it.copy(calibrated = on) }
    fun forgetSpeaker(id: String) = SoundRepo.forget(id)

    fun measure() {
        if (calib.busy) return
        val takes = if (calib.done) emptyList() else calib.takes
        calib = CalibUi(takes, busy = true)
        engine.player.pause()
        calibJob = viewModelScope.launch {
            calib = try {
                val all = takes + calibrator.take()
                if (all.size < TAKES) CalibUi(all) else {
                    val r = withContext(Dispatchers.Default) { CalibMath.solve(all) }
                    if (r.spreadDb > 4.0) CalibUi(message = "Las tres tomas salieron muy distintas. Repite sin mover el parlante y con el celular siempre apuntando a él.")
                    else {
                        SoundRepo.editSpeaker { it.copy(calibration = r.filters, calibrated = true) }
                        CalibUi(all, done = true, message = if (r.filters.isEmpty()) "Ya suena parejo: no hizo falta corregir." else "Listo. Corrección aplicada con ${r.filters.size} ${if (r.filters.size == 1) "ajuste" else "ajustes"}.")
                    }
                }
            } catch (e: Calibrator.Bad) { CalibUi(takes, message = e.message) }
        }
    }

    fun cancelMeasure() { calibJob?.cancel(); calib = CalibUi() }

    /** Elegir un preset parte limpio: suma cero de tono y bandas, para que suene como fue diseñado. */
    fun selectPreset(p: Preset) = SoundRepo.pick(p)

    fun setStrength(p: Int) = set(s.copy(strength = ((p / 10.0).roundToInt() * 10).coerceIn(50, 200)))

    var check by mutableStateOf(CheckUi()); private set

    /** Alterna normal y «radio» sobre lo que esté sonando. */
    fun runCheck() {
        if (check.running) return
        check = CheckUi(running = true)
        viewModelScope.launch {
            EngineCheck.run { thin -> check = CheckUi(running = true, radio = thin) }
            check = CheckUi(done = true)
        }
    }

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

    fun setDac(c: DacConfig) = set(s.copy(dac = c))

    fun saveCurrentAsPreset(name: String): Boolean = try {
        val p = customStore.save(name, s.chain())
        customPresets = customStore.list()
        set(s.copy(strength = 100)) // la curva guardada ya trae la fuerza aplicada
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

    override fun onCleared() { SoundRepo.removeListener(sync); engine.release(); fx.release(); super.onCleared() }

    companion object { const val TAKES = 3; const val STEP_MS = 1250L; private val CUES = listOf(Cue.LINK, Cue.SPEAKER, Cue.SOUND, Cue.POWER) }
}

data class CheckUi(val running: Boolean = false, val radio: Boolean = false, val done: Boolean = false)

/** Estado de la calibración en pantalla. */
data class CalibUi(val takes: List<Take> = emptyList(), val busy: Boolean = false, val done: Boolean = false, val message: String? = null)
