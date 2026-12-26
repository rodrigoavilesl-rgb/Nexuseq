package cl.nexus.eq.fx

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/** Reproduce los sonidos por la misma salida que la música, sin pedirle a Spotify que pare ni baje. */
class ShipSounds {
    @Volatile var enabled = true
    private val pcm = ConcurrentHashMap<Cue, ShortArray>()
    private val exec = Executors.newSingleThreadExecutor()
    private val live = LinkedHashMap<Cue, AudioTrack>()

    init { exec.execute { Cue.entries.forEach(::load) } }

    private fun load(c: Cue) = pcm.getOrPut(c) { ShipSynth.render(c).let { f -> ShortArray(f.size) { (f[it] * 32767).toInt().toShort() } } }

    fun play(c: Cue) {
        if (!enabled) return
        exec.execute {
            runCatching {
                val d = load(c)
                live.remove(c)?.release()
                live[c] = AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(AudioFormat.Builder().setSampleRate(ShipSynth.FS).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                    .setBufferSizeInBytes(d.size * 2).setTransferMode(AudioTrack.MODE_STATIC).build().apply { write(d, 0, d.size); play() }
            }
        }
    }

    fun stop(c: Cue) = exec.execute { live.remove(c)?.let { t -> runCatching { t.pause() }; t.release() } }

    fun release() { exec.execute { live.values.forEach { it.release() }; live.clear() }; exec.shutdown() }
}
