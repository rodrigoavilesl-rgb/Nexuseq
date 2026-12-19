package cl.nexus.eq.nowplaying

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import androidx.core.app.NotificationManagerCompat
import cl.nexus.eq.system.ALLOWED_PACKAGES

/** Lee y controla la sesión de medios activa (Spotify, etc.) mediante MediaSessionManager. */
class NowPlayingController(private val context: Context) {
    private val msm = context.getSystemService(MediaSessionManager::class.java)
    private val component = ComponentName(context, NexusNotificationListener::class.java)
    private var controller: MediaController? = null

    fun hasAccess(): Boolean = NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    /** Vuelve a evaluar las sesiones activas y devuelve el estado, o null si no hay acceso o sesión. */
    fun poll(): TransportState? {
        if (!hasAccess()) { controller = null; return null }
        val sessions = try { msm.getActiveSessions(component) } catch (_: SecurityException) { return null }
        val candidates = sessions.map { Candidate(it.packageName, it.playbackState?.state == PlaybackState.STATE_PLAYING) }
        val pick = chooseSession(candidates, ALLOWED_PACKAGES)
        controller = pick?.let { p -> sessions.first { it.packageName == p.pkg } }
        val c = controller ?: return null
        val meta = c.metadata
        val ps = c.playbackState
        val playing = ps?.state == PlaybackState.STATE_PLAYING
        val duration = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val pos = if (ps == null) 0L else estimatePosition(ps.position, ps.lastPositionUpdateTime, SystemClock.elapsedRealtime(), ps.playbackSpeed, playing, duration)
        return TransportState(
            source = appLabel(c.packageName),
            title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "Sin título",
            artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: "",
            playing = playing,
            positionMs = pos,
            durationMs = duration,
        )
    }

    fun transport() = Transport(
        onPrev = { controller?.transportControls?.skipToPrevious() },
        onPlayPause = {
            val c = controller
            if (c != null) if (c.playbackState?.state == PlaybackState.STATE_PLAYING) c.transportControls.pause() else c.transportControls.play()
        },
        onNext = { controller?.transportControls?.skipToNext() },
        onSeek = { controller?.transportControls?.seekTo(it) },
    )
}
