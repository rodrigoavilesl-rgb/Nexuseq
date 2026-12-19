package cl.nexus.eq.player

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import cl.nexus.eq.dsp.EqAudioProcessor

/** Reproductor de archivos locales con la cadena DSP de NexusEQ y salida PCM float (Hi-Res). */
@UnstableApi
class PlayerEngine(context: Context) {
    val eq = EqAudioProcessor()
    val player: ExoPlayer = ExoPlayer.Builder(context, EqRenderersFactory(context, eq)).build()

    fun release() = player.release()

    private class EqRenderersFactory(context: Context, private val eq: EqAudioProcessor) : DefaultRenderersFactory(context) {
        override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
            DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(true)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .setAudioProcessors(arrayOf(eq))
                .build()
    }
}
