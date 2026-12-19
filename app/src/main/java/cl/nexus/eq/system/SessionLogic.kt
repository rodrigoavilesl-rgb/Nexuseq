package cl.nexus.eq.system

private const val OPEN = "android.media.action.OPEN_AUDIO_EFFECT_CONTROL_SESSION"
private const val CLOSE = "android.media.action.CLOSE_AUDIO_EFFECT_CONTROL_SESSION"
private const val PANEL = "android.media.action.DISPLAY_AUDIO_EFFECT_CONTROL_PANEL"

/** Broadcast de sesión (Spotify abre/cierra su sesión): ATTACH, DETACH o null si hay que ignorarlo. */
fun resolveSessionAction(action: String?, session: Int, pkg: String?, allowed: Set<String>): String? {
    if (session <= 0 || pkg == null || pkg !in allowed) return null
    return when (action) {
        OPEN -> SystemEqService.ACTION_ATTACH
        CLOSE -> SystemEqService.ACTION_DETACH
        else -> null
    }
}

/**
 * Panel de efectos: Spotify abre la app elegida en «Ecualizador» con su sesión de audio.
 * Se engancha desde la actividad en primer plano, donde Android siempre permite iniciar el servicio.
 */
fun resolvePanelAction(action: String?, session: Int): String? =
    if (action == PANEL && session > 0) SystemEqService.ACTION_ATTACH else null
