package cl.nexus.eq.nowplaying

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.SystemClock
import android.view.KeyEvent
import androidx.core.content.ContextCompat

/** Lo que Spotify avisa de la canción actual. */
data class SpotifyTrack(val id: String, val title: String, val artist: String, val lengthMs: Long, val playing: Boolean, val positionMs: Long, val at: Long)

/**
 * Enlace directo con Spotify, sin acceso a notificaciones. Escucha los avisos que Spotify emite si está activo
 * «Estado de transmisión del dispositivo» y manda las teclas multimedia estándar de Android.
 */
object SpotifyLink {
    private const val META = "com.spotify.music.metadatachanged"
    private const val STATE = "com.spotify.music.playbackstatechanged"
    @Volatile var track: SpotifyTrack? = null; private set
    var onChange: () -> Unit = {}
    private var ready = false
    private lateinit var am: AudioManager

    fun init(ctx: Context) {
        if (ready) return
        ready = true
        val app = ctx.applicationContext
        am = app.getSystemService(AudioManager::class.java)
        ContextCompat.registerReceiver(app, object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                val next = merge(
                    track, i.action, i.getStringExtra("id"), i.getStringExtra("track"), i.getStringExtra("artist"),
                    if (i.hasExtra("length")) i.getIntExtra("length", 0).toLong() else null,
                    if (i.hasExtra("playing")) i.getBooleanExtra("playing", false) else null,
                    if (i.hasExtra("playbackPosition")) i.getIntExtra("playbackPosition", 0).toLong() else null, SystemClock.elapsedRealtime(),
                )
                if (next != track) { track = next; onChange() }
            }
        }, IntentFilter().apply { addAction(META); addAction(STATE) }, ContextCompat.RECEIVER_EXPORTED)
    }

    /** Une un aviso con lo que ya se sabía: el de estado no siempre trae el nombre de la canción. */
    internal fun merge(old: SpotifyTrack?, action: String?, id: String?, title: String?, artist: String?, length: Long?, playing: Boolean?, pos: Long?, now: Long): SpotifyTrack? {
        if (action != META && action != STATE) return old
        val t = title?.trim()?.take(200).orEmpty()
        if (t.isEmpty() && old == null) return null
        val base = if (t.isEmpty()) old!! else SpotifyTrack(id.orEmpty(), t, artist?.trim()?.take(200).orEmpty(), length ?: 0L, old?.playing ?: true, 0L, now)
        return base.copy(playing = playing ?: base.playing, positionMs = pos ?: if (t.isEmpty()) base.positionMs else 0L, at = if (pos != null || t.isNotEmpty()) now else base.at)
    }

    fun state(): TransportState? = track?.let {
        val playing = it.playing && am.isMusicActive
        TransportState("Spotify", it.title, it.artist, playing, estimatePosition(it.positionMs, it.at, SystemClock.elapsedRealtime(), 1f, playing, it.lengthMs), it.lengthMs)
    }

    val musicActive: Boolean get() = ready && am.isMusicActive

    private fun key(code: Int) { if (ready) for (a in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) am.dispatchMediaKeyEvent(KeyEvent(a, code)) }
    fun transport() = Transport({ key(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }, { key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }, { key(KeyEvent.KEYCODE_MEDIA_NEXT) }, null)
}
