package cl.nexus.eq.system

import cl.nexus.eq.presets.Presets
import kotlinx.coroutines.delay

/**
 * Prueba de oído: alterna tres veces el sonido del usuario con uno de radio a pilas (400 Hz–6 kHz).
 * No mide: un Visualizer sobre la mezcla global (sesión 0) dejó sin respuesta al emulador, así que no se usa.
 */
object EngineCheck {
    const val PHASE_MS = 2400L
    private val radio = Presets.byId("mezcla_translation")!!.filters

    suspend fun run(onPhase: (Boolean) -> Unit) {
        try {
            repeat(3) { for (thin in listOf(false, true)) { SoundRepo.probe(if (thin) radio else null); onPhase(thin); delay(PHASE_MS) } }
        } finally { SoundRepo.probe(null) }
    }
}
