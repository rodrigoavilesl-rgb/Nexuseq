package cl.nexus.eq.system

import java.util.concurrent.CopyOnWriteArrayList

/** Estado compartido entre la interfaz y el servicio de sesiones. */
object SystemEqBridge {
    @Volatile var sound: SoundState = SoundState(); private set

    /** true cuando la interfaz ya publicó un estado; si no, el servicio lee el guardado. */
    @Volatile var ready: Boolean = false; private set

    @Volatile var sessionCount: Int = 0; private set
    /** Última sesión de audio enganchada (la usa el analizador de espectro). */
    @Volatile var activeSession: Int = 0; private set
    /** Bandas que aceptó el motor de este teléfono; 0 = sin enlace. */
    @Volatile var engineBands: Int = 0
    /** Cuánto está bajado el volumen del teléfono, en dB. */
    @Volatile var attenuationDb: Double = 0.0
    @Volatile var lastEvent: String = "sin eventos todavía"; private set

    /** Virtualizer / BassBoost, fuerza 0..1000 como en Android. */
    @Volatile var spaceStrength: Int = 0; private set
    @Volatile var bassStrength: Int = 0; private set

    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    fun publishSessions(ids: Collection<Int>) {
        sessionCount = ids.size
        activeSession = ids.lastOrNull() ?: 0
        if (ids.isEmpty()) engineBands = 0
    }

    fun log(msg: String) { lastEvent = msg }

    fun update(s: SoundState, space: Int, bass: Int) {
        sound = s
        spaceStrength = space.coerceIn(0, 1000)
        bassStrength = bass.coerceIn(0, 1000)
        ready = true
        listeners.forEach { it() }
    }

    fun addListener(l: () -> Unit) { listeners.addIfAbsent(l) }
    fun removeListener(l: () -> Unit) { listeners.remove(l) }
}
