package cl.nexus.eq.nowplaying

/** Una sesión de medios candidata (app + si está reproduciendo). */
data class Candidate(val pkg: String, val playing: Boolean)

/**
 * Elige qué sesión mostrar: 1) reproduciendo en una app de música permitida,
 * 2) reproduciendo en cualquier app, 3) pausada en app permitida, 4) la primera.
 */
fun chooseSession(candidates: List<Candidate>, allowed: Set<String>): Candidate? =
    candidates.firstOrNull { it.playing && it.pkg in allowed }
        ?: candidates.firstOrNull { it.playing }
        ?: candidates.firstOrNull { it.pkg in allowed }
        ?: candidates.firstOrNull()

/** Posición estimada: la última conocida + tiempo transcurrido × velocidad, sin pasar de la duración. */
fun estimatePosition(positionMs: Long, updateTime: Long, now: Long, speed: Float, playing: Boolean, durationMs: Long): Long {
    if (!playing) return positionMs
    val elapsed = (now - updateTime).coerceAtLeast(0)
    val p = positionMs + (elapsed * speed).toLong()
    return if (durationMs > 0) p.coerceAtMost(durationMs) else p
}

fun formatTime(ms: Long): String {
    val s = (ms.coerceAtLeast(0) / 1000)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

fun appLabel(pkg: String): String = when (pkg) {
    "com.spotify.music" -> "Spotify"
    "deezer.android.app" -> "Deezer"
    "com.apple.android.music" -> "Apple Music"
    else -> pkg
}

/** Estado de reproducción mostrado en la tarjeta «Ahora suena». */
data class TransportState(
    val source: String,
    val title: String,
    val artist: String,
    val playing: Boolean,
    val positionMs: Long,
    val durationMs: Long,
)

/** Acciones de transporte sobre la fuente activa. */
class Transport(
    val onPrev: () -> Unit,
    val onPlayPause: () -> Unit,
    val onNext: () -> Unit,
    /** null = la fuente no permite adelantar. */
    val onSeek: ((Long) -> Unit)?,
)
