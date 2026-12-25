package cl.nexus.eq.system

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import cl.nexus.eq.presets.KeyValueStore
import cl.nexus.eq.ui.EqSettings
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Dueño único del ajuste vigente. Lo comparten la pantalla y el servicio, por eso el cambio de parlante
 * funciona igual con la app cerrada. Todo ocurre en el hilo principal.
 */
object SoundRepo {
    private lateinit var book: SpeakerBook
    private lateinit var am: AudioManager
    private var ready = false
    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    var bypass = false; private set
    /** Nombre del parlante recién estrenado, para avisar en pantalla. */
    var fresh: String? = null; private set

    val speaker: Speaker get() = book.current
    val speakers: List<Speaker> get() = book.all()

    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(d: Array<out AudioDeviceInfo>?) = arrive(route())
        override fun onAudioDevicesRemoved(d: Array<out AudioDeviceInfo>?) = arrive(route())
    }

    fun init(ctx: Context) {
        if (ready) return
        ready = true
        val sp = ctx.applicationContext.getSharedPreferences(SystemEqService.PREFS, Context.MODE_PRIVATE)
        book = SpeakerBook(object : KeyValueStore {
            override fun getString(k: String) = sp.getString(k, null)
            override fun putString(k: String, v: String) = sp.edit().putString(k, v).apply()
        })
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
    fun edit(f: (EqSettings) -> EqSettings) = editSpeaker { it.copy(settings = f(it.settings)) }
    fun editSpeaker(f: (Speaker) -> Speaker) { fresh = null; book.update(f(book.current)); publish() }
    fun forget(id: String) { book.forget(id); publish() }
    fun compare(on: Boolean) { if (bypass != on) { bypass = on; publish() } }

    private var probing: List<cl.nexus.eq.dsp.FilterSpec>? = null
    /** Sonido de prueba pasajero; no se guarda ni toca el ajuste del usuario. */
    fun probe(f: List<cl.nexus.eq.dsp.FilterSpec>?) { if (probing !== f) { probing = f; publish() } }

    fun sound(): SoundState = probing?.let { SoundState(it) } ?: speaker.settings.sound(bypass, speaker.fixes())

    private fun publish() {
        val s = speaker.settings
        SystemEqBridge.update(sound(), s.space * 10, s.bassBoost * 10)
        listeners.forEach { it() }
    }

    fun addListener(l: () -> Unit) { listeners.addIfAbsent(l) }
    fun removeListener(l: () -> Unit) { listeners.remove(l) }
}
