package cl.nexus.eq.system

import cl.nexus.eq.dsp.FilterSpec
import java.util.concurrent.CopyOnWriteArrayList

/** Estado compartido entre la UI y el servicio de sesiones del sistema. */
object SystemEqBridge {
    data class Snapshot(val filters: List<FilterSpec>, val preampDb: Double, val ampDb: Double)

    @Volatile
    var snapshot: Snapshot = Snapshot(emptyList(), 0.0, 0.0)
        private set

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
