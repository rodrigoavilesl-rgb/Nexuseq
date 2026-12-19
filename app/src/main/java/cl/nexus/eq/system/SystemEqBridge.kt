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
