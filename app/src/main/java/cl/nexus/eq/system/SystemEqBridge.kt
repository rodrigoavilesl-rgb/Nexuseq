package cl.nexus.eq.system

import cl.nexus.eq.dsp.FilterSpec
import java.util.concurrent.CopyOnWriteArrayList

/** Estado compartido entre la UI y el servicio de sesiones del sistema. */
object SystemEqBridge {
    data class Snapshot(val filters: List<FilterSpec>, val preampDb: Double, val ampDb: Double)

    @Volatile
    var snapshot: Snapshot = Snapshot(emptyList(), 0.0, 0.0)
        private set

    /** Sesiones de audio enganchadas ahora mismo (las publica [SystemEqService]). */
    @Volatile
    var sessionCount: Int = 0
        private set

    fun publishSessionCount(n: Int) {
        sessionCount = n
    }

    /** Último evento de enlace (para diagnosticar desde la UI). */
    @Volatile
    var lastEvent: String = "sin eventos todavía"
        private set

    fun log(msg: String) {
        lastEvent = msg
    }

    /** Efectos de sistema (Virtualizer / BassBoost), fuerza 0..1000 como en Android. */
    @Volatile
    var spaceStrength: Int = 0
        private set

    @Volatile
    var bassStrength: Int = 0
        private set

    fun clampStrength(v: Int): Int = v.coerceIn(0, 1000)

    fun updateEffects(space: Int, bass: Int) {
        spaceStrength = clampStrength(space)
        bassStrength = clampStrength(bass)
        listeners.forEach { it() }
    }

    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    fun update(filters: List<FilterSpec>, preampDb: Double, ampDb: Double) {
        snapshot = Snapshot(filters.toList(), preampDb, ampDb)
        listeners.forEach { it() }
    }

    fun addListener(l: () -> Unit) {
        listeners.addIfAbsent(l)
    }

    fun removeListener(l: () -> Unit) {
        listeners.remove(l)
    }
}
