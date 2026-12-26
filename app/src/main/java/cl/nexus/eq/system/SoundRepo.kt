package cl.nexus.eq.system

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import cl.nexus.eq.nowplaying.SpotifyLink
import cl.nexus.eq.presets.KeyValueStore
import cl.nexus.eq.presets.Preset
import cl.nexus.eq.presets.Presets
import cl.nexus.eq.ui.EqSettings
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Dueño único del ajuste vigente. Lo comparten la pantalla y el servicio, por eso el cambio de parlante
 * funciona igual con la app cerrada. Todo ocurre en el hilo principal.
 */
object SoundRepo {
    private lateinit var book: SpeakerBook
    private lateinit var artists: ArtistSounds
    private lateinit var am: AudioManager
    private var ready = false
    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    var bypass = false; private set

    /**
     * Encendido por etapas: 0 apagado, 1 enlace, 2 parlante, 3 sonido a media fuerza, 4 completo.
     * Cada etapa cambia de verdad lo que suena. Solo se guarda apagado o encendido.
     */
    var stage = 0; private set
    val powered: Boolean get() = stage == FULL
    private lateinit var savePower: (Boolean) -> Unit
    /** Nombre del parlante recién estrenado, para avisar en pantalla. */
    var fresh: String? = null; private set

    val speaker: Speaker get() = book.current
    /** Artista que está sonando en Spotify, si Spotify lo avisa. */
    val artist: String? get() = SpotifyLink.track?.artist?.takeIf { it.isNotEmpty() }
    /** El artista actual tiene su propio sonido. */
    val byArtist: Boolean get() = artists.has(artist)
    /** Lo que suena de verdad: el ajuste del parlante con el sonido del artista encima. */
    val settings: EqSettings get() = artists.over(book.current.settings, artist)
    val speakers: List<Speaker> get() = book.all()

    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(d: Array<out AudioDeviceInfo>?) = arrive(route())
        override fun onAudioDevicesRemoved(d: Array<out AudioDeviceInfo>?) = arrive(route())
    }

    fun init(ctx: Context) {
        if (ready) return
        ready = true
        val sp = ctx.applicationContext.getSharedPreferences(SystemEqService.PREFS, Context.MODE_PRIVATE)
        val kv = object : KeyValueStore {
            override fun getString(k: String) = sp.getString(k, null)
            override fun putString(k: String, v: String) = sp.edit().putString(k, v).apply()
        }
        book = SpeakerBook(kv); artists = ArtistSounds(kv)
        SpotifyLink.init(ctx); SpotifyLink.onChange = { publish() }
        stage = if (sp.getBoolean(KEY_POWER, false)) FULL else 0
        savePower = { sp.edit().putBoolean(KEY_POWER, it).apply() }
        am = ctx.applicationContext.getSystemService(AudioManager::class.java)
        am.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        arrive(route())
        publish()
    }

    /** Android manda la música a lo último externo: Bluetooth, luego USB, luego cable. */
    private fun route(): Route {
        val out = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        fun pick(kind: RouteKind, vararg t: Int) = out.firstOrNull { it.type in t }?.let {
            val n = it.productName?.toString()?.trim().orEmpty()
            Route(kind, if (n.isEmpty() || n == Build.MODEL) (if (kind == RouteKind.WIRED) "Salida de cable" else kind.label) else n)
        }
        return pick(RouteKind.BLUETOOTH, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, 26, 27) // 26/27: BLE audífono y parlante
            ?: pick(RouteKind.USB, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE)
            ?: pick(RouteKind.WIRED, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_LINE_ANALOG)
            ?: Route(RouteKind.PHONE, "Este teléfono")
    }

    internal fun arrive(r: Route) {
        val before = book.current.id
        val new = book.arrive(r)
        if (book.current.id == before) return
        fresh = if (new) book.current.name else null
        SystemEqBridge.log("sonando en ${book.current.name} · ${book.current.settings.presetName}")
        publish()
    }

    /** El aviso de «parlante nuevo» se va apenas el usuario ajusta algo. */
    fun edit(f: (EqSettings) -> EqSettings) {
        val n = f(settings); val a = artist
        // Con sonido de artista activo, el preset elegido es para él y el del parlante queda como estaba.
        if (a != null && byArtist) { artists.put(a, n); editSpeaker { it.copy(settings = n.withPreset(it.settings)) } } else editSpeaker { it.copy(settings = n) }
    }

    fun pinArtist(on: Boolean) { val a = artist ?: return; if (on) artists.put(a, settings) else artists.remove(a); publish() }

    fun pick(p: Preset) = edit { it.copy(presetId = p.id, presetName = p.name, base = p.filters, autoPreamp = true, bands = List(10) { 0.0 }, bass = 0.0, mid = 0.0, treble = 0.0) }

    /** Siguiente de los rápidos, para la notificación. */
    fun nextQuick() { val i = Presets.QUICK.indexOf(settings.presetId); pick(Presets.byId(Presets.QUICK[(i + 1) % Presets.QUICK.size])!!) }
    fun editSpeaker(f: (Speaker) -> Speaker) { fresh = null; book.update(f(book.current)); publish() }
    fun forget(id: String) { book.forget(id); publish() }
    fun compare(on: Boolean) { if (bypass != on) { bypass = on; publish() } }

    private var probing: List<cl.nexus.eq.dsp.FilterSpec>? = null
    /** Sonido de prueba pasajero; no se guarda ni toca el ajuste del usuario. */
    fun probe(f: List<cl.nexus.eq.dsp.FilterSpec>?) { if (probing !== f) { probing = f; publish() } }

    fun toStage(n: Int) { stage = n.coerceIn(0, FULL); if (stage == 0 || stage == FULL) savePower(stage == FULL); publish() }

    fun sound(): SoundState = probing?.let { SoundState(it) } ?: staged(speaker.copy(settings = settings), stage, bypass)

    private fun publish() {
        val s = settings
        val full = stage == FULL && !bypass
        SystemEqBridge.update(sound(), if (full) s.space * 10 else 0)
        listeners.forEach { it() }
    }

    const val FULL = 4
    private const val KEY_POWER = "power"

    /** Qué suena en cada etapa. Apagado = original al mismo volumen percibido, para que encender no sea solo «más fuerte». */
    fun staged(sp: Speaker, stage: Int, bypass: Boolean = false): SoundState {
        val s = sp.settings
        return when {
            bypass || stage <= 1 -> s.sound(true, sp.fixes(), sp.clean)
            stage == 2 -> EqSettings(dac = s.dac).sound(extra = sp.fixes(), clean = sp.clean)
            stage == 3 -> s.copy(strength = s.strength / 2, amp = 0.0, bassBoost = 0, space = 0).sound(extra = sp.fixes(), clean = sp.clean)
            else -> s.sound(extra = sp.fixes(), clean = sp.clean)
        }
    }

    fun addListener(l: () -> Unit) { listeners.addIfAbsent(l) }
    fun removeListener(l: () -> Unit) { listeners.remove(l) }
}
