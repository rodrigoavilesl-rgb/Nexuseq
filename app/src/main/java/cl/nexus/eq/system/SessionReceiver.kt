package cl.nexus.eq.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.audiofx.AudioEffect
import androidx.core.content.ContextCompat

/** Recibe de Spotify/Deezer/Apple Music la apertura y cierre de su sesión de audio. */
class SessionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val session = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, AudioEffect.ERROR_BAD_VALUE)
        val pkg = intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME)
        val short = intent.action?.substringAfterLast('.')
        val action = resolveSessionAction(intent.action, session, pkg, ALLOWED_PACKAGES)
        if (action == null) {
            SystemEqBridge.log("broadcast ignorado: $short pkg=$pkg sesión=$session")
            return
        }
        SystemEqBridge.log("recibido $short de $pkg sesión=$session → iniciando servicio")
        val svc = Intent(context, SystemEqService::class.java).setAction(action).putExtra(SystemEqService.EXTRA_SESSION, session)
        try {
            ContextCompat.startForegroundService(context, svc)
        } catch (e: Exception) {
            SystemEqBridge.log("Android bloqueó el servicio (${e.javaClass.simpleName}). Quita la restricción de batería de NEXUS.EQ")
        }
    }
}
