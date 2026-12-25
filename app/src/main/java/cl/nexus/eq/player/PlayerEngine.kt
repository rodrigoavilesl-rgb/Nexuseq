package cl.nexus.eq.player

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import cl.nexus.eq.dsp.DacConfig
import java.nio.ByteBuffer

/** Reproductor de archivos propios con la cadena Hi-Res y salida PCM float. */
@UnstableApi
class PlayerEngine(context: Context) {
    val hires = HiResProcessor()
    val player: ExoPlayer = ExoPlayer.Builder(context, Factory(context, hires)).build()

    /** El cambio de DAC cambia la frecuencia de salida: se reabre la salida en la misma posición. */
    fun setDac(c: DacConfig) {
        if (hires.dac == c) return
        hires.dac = c
        if (player.mediaItemCount > 0) { player.stop(); player.prepare() }
    }

    fun release() = player.release()

    private class Factory(context: Context, private val p: HiResProcessor) : DefaultRenderersFactory(context) {
        override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
            HiResAudioSink(DefaultAudioSink.Builder(context).setEnableFloatOutput(true).build(), p)
    }
}

/**
 * Procesa ANTES de DefaultAudioSink. Con salida float, ese componente se salta cualquier AudioProcessor propio en
 * archivos de 24/32 bit: en v2.5 los archivos Hi-Res sonaban sin ecualizar. Aquí todos pasan por la cadena.
 */
@UnstableApi
class HiResAudioSink(sink: AudioSink, private val dsp: HiResProcessor) : ForwardingAudioSink(sink) {
    private var active = false
    private var pending: ByteBuffer? = null

    override fun configure(inputFormat: Format, specifiedBufferSize: Int, outputChannels: IntArray?) {
        active = inputFormat.sampleMimeType == MimeTypes.AUDIO_RAW && HiResProcessor.isSupported(inputFormat.pcmEncoding)
        if (!active) { super.configure(inputFormat, specifiedBufferSize, outputChannels); return }
        val rate = dsp.configure(inputFormat.sampleRate, inputFormat.channelCount, inputFormat.pcmEncoding)
        val out = inputFormat.buildUpon().setSampleRate(rate).setPcmEncoding(C.ENCODING_PCM_FLOAT).build()
        super.configure(out, 0, outputChannels)
    }

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        if (!active) return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
        val out = pending ?: dsp.process(buffer).also { pending = it }
        if (!super.handleBuffer(out, presentationTimeUs, encodedAccessUnitCount)) return false
        pending = null
        buffer.position(buffer.limit())
        return true
    }

    override fun flush() { pending = null; dsp.flush(); super.flush() }

    override fun reset() { pending = null; super.reset() }
}
