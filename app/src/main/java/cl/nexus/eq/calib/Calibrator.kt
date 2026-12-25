package cl.nexus.eq.calib

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** Emite el barrido por la salida actual y lo graba con el micrófono del teléfono. El audio vive en memoria y se descarta. */
class Calibrator(private val ctx: Context) {
    class Bad(msg: String) : Exception(msg)

    @SuppressLint("MissingPermission") // la pantalla pide RECORD_AUDIO antes de llegar aquí
    suspend fun take(): Take = withContext(Dispatchers.IO) {
        val am = ctx.getSystemService(AudioManager::class.java)
        val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
        val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(attrs).build()
        am.requestAudioFocus(focus) // pausa Spotify mientras se mide
        val fs = CalibMath.FS
        val sweep = CalibMath.sweep(SWEEP_S)
        val pcm = ShortArray(sweep.size * 2) { (sweep[it / 2] * 32767).toInt().toShort() }
        val raw = am.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"
        var rec: AudioRecord? = null; var track: AudioTrack? = null
        try {
            rec = AudioRecord(
                if (raw) MediaRecorder.AudioSource.UNPROCESSED else MediaRecorder.AudioSource.VOICE_RECOGNITION,
                fs, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, fs * 2,
            )
            if (rec.state != AudioRecord.STATE_INITIALIZED) throw Bad("No pude abrir el micrófono. Cierra otras apps que lo usen y repite.")
            am.getDevices(AudioManager.GET_DEVICES_INPUTS).firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC }?.let { rec.preferredDevice = it }
            track = AudioTrack.Builder().setAudioAttributes(attrs)
                .setAudioFormat(AudioFormat.Builder().setSampleRate(fs).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                .setBufferSizeInBytes(pcm.size * 2).setTransferMode(AudioTrack.MODE_STATIC).build()
            track.write(pcm, 0, pcm.size)
            val settle = (0.6 * fs).toInt(); val quiet = (1.5 * fs).toInt()
            val total = settle + quiet + sweep.size + fs // 1 s extra: retardo Bluetooth y eco
            val buf = ShortArray(total); var n = 0; var playing = false
            rec.startRecording()
            while (n < total) {
                ensureActive()
                if (!playing && n >= settle + quiet) { track.play(); playing = true }
                val limit = if (!playing) settle + quiet - n else total - n
                val r = rec.read(buf, n, limit.coerceAtMost(2048))
                if (r <= 0) throw Bad("El micrófono dejó de entregar audio. Repite la toma.")
                n += r
            }
            fun seg(a: Int, b: Int) = FloatArray(b - a) { buf[a + it] / 32768f }
            val sig = seg(settle + quiet, total)
            val t = CalibMath.take(seg(settle, settle + quiet), sig, sweep)
            CalibMath.problem(t, sig.maxOf { abs(it) })?.let { throw Bad(it) }
            t
        } finally {
            runCatching { track?.stop() }; track?.release()
            runCatching { rec?.stop() }; rec?.release()
            am.abandonAudioFocusRequest(focus)
        }
    }

    companion object { const val SWEEP_S = 6.0 }
}
