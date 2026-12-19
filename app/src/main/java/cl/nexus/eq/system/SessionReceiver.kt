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
        val pkg = intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME) ?: return
        if (pkg !in ALLOWED_PACKAGES || session <= 0) return
        val action = when (intent.action) {
            AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> SystemEqService.ACTION_ATTACH
            AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> SystemEqService.ACTION_DETACH
            else -> return
        }
        val svc = Intent(context, SystemEqService::class.java).setAction(action).putExtra(SystemEqService.EXTRA_SESSION, session)
        runCatching { ContextCompat.startForegroundService(context, svc) }
    }
}
