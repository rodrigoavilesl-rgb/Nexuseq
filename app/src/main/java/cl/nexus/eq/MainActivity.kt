package cl.nexus.eq

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.media.audiofx.AudioEffect
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.media3.common.util.UnstableApi
import android.content.pm.PackageManager
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import cl.nexus.eq.system.SpectrumTap
import cl.nexus.eq.ui.Actions
import cl.nexus.eq.ui.Outside
import cl.nexus.eq.ui.SPECTRUM_BANDS
import cl.nexus.eq.nowplaying.NowPlayingController
import cl.nexus.eq.nowplaying.SpotifyLink
import cl.nexus.eq.nowplaying.Transport
import cl.nexus.eq.nowplaying.TransportState
import cl.nexus.eq.system.SystemEqBridge
import cl.nexus.eq.system.SystemEqService
import cl.nexus.eq.system.resolvePanelAction
import cl.nexus.eq.ui.EqScreen
import cl.nexus.eq.ui.EqViewModel
import cl.nexus.eq.ui.NexusTheme
import kotlinx.coroutines.delay

@UnstableApi
class MainActivity : ComponentActivity() {
    private val vm: EqViewModel by viewModels()
    private lateinit var np: NowPlayingController

    private val pickAudio = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> -> vm.playFiles(uris) }
    private val pickText = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let { u ->
            val text = runCatching { contentResolver.openInputStream(u)?.bufferedReader()?.use { it.readText() } }.getOrNull()
            if (text != null) vm.importAutoEq(text)
        }
    }
    private val askMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> hasSpectrum = ok }
    private var hasSpectrum = false
    internal val tap = SpectrumTap(SPECTRUM_BANDS)
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private fun localState(): TransportState? {
        val pl = vm.engine.player
        if (pl.mediaItemCount == 0) return null
        val md = pl.mediaMetadata
        val fallback = pl.currentMediaItem?.localConfiguration?.uri?.lastPathSegment?.substringAfterLast('/') ?: "archivo"
        return TransportState(
            source = "Archivo local",
            title = md.title?.toString() ?: fallback,
            artist = md.artist?.toString() ?: "",
            playing = pl.isPlaying,
            positionMs = pl.currentPosition,
            durationMs = pl.duration.takeIf { it > 0 } ?: 0L,
        )
    }

    private fun localTransport() = Transport(
        onPrev = { vm.engine.player.seekToPrevious() },
        onPlayPause = { val p = vm.engine.player; if (p.isPlaying) p.pause() else p.play() },
        onNext = { vm.engine.player.seekToNext() },
        onSeek = { vm.engine.player.seekTo(it) },
    )

    /** Spotify > Ecualizador abre esta pantalla con su sesión: se engancha desde primer plano. */
    private fun handlePanelIntent(intent: Intent?) {
        val session = intent?.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, AudioEffect.ERROR_BAD_VALUE) ?: return
        val action = resolvePanelAction(intent.action, session) ?: return
        SystemEqBridge.log("panel abierto por ${intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME)} sesión=$session → enganchando")
        try {
            ContextCompat.startForegroundService(
                this,
                Intent(this, SystemEqService::class.java).setAction(action).putExtra(SystemEqService.EXTRA_SESSION, session),
            )
        } catch (e: Exception) {
            SystemEqBridge.log("no se pudo iniciar el servicio: ${e.javaClass.simpleName}")
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handlePanelIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        handlePanelIntent(intent)
        np = NowPlayingController(this)
        if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        askSpectrumState()
        val animate = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
        setContent {
            NexusTheme {
                var out by remember { mutableStateOf(Outside()) }
                LaunchedEffect(Unit) {
                    repeatOnLifecycle(Lifecycle.State.STARTED) {
                        while (true) {
                            val ext = (if (BuildConfig.NOW_PLAYING) np.poll() else null) ?: if (SystemEqBridge.sessionCount > 0) SpotifyLink.state() else null
                            val local = localState()
                            // La fuente externa manda si suena, o si no hay archivo propio reproduciéndose.
                            val external = ext != null && (ext.playing || local?.playing != true)
                            val track = if (external) ext else local
                            if (hasSpectrum) tap.follow(if (local?.playing == true) vm.engine.player.audioSessionId else SystemEqBridge.activeSession)
                            out = Outside(
                                links = SystemEqBridge.sessionCount, engineBands = SystemEqBridge.engineBands, attenuationDb = SystemEqBridge.attenuationDb,
                                event = SystemEqBridge.lastEvent, format = vm.engine.hires.format,
                                hasNotifAccess = !BuildConfig.NOW_PLAYING || np.hasAccess(), hasSpectrum = hasSpectrum, playing = SpotifyLink.musicActive,
                                track = track, transport = if (track == null) null else if (external) (if (BuildConfig.NOW_PLAYING && np.hasAccess()) np.transport() else SpotifyLink.transport()) else localTransport(),
                            )
                            delay(500)
                        }
                    }
                }
                EqScreen(
                    vm, out, levels = { tap.levels }, animate = animate, startTab = intent.getIntExtra("tab", 0), gateAt = if (BuildConfig.DEBUG) intent.getFloatExtra("gate", -1f) else -1f,
                    act = Actions(
                        openAudio = { pickAudio.launch(arrayOf("audio/*")) },
                        openAutoEq = { pickText.launch(arrayOf("text/*", "application/octet-stream")) },
                        battery = { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) },
                        notifAccess = { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
                        wakeSpectrum = { askMic.launch(Manifest.permission.RECORD_AUDIO) },
                        openSpotify = { packageManager.getLaunchIntentForPackage("com.spotify.music")?.let { startActivity(it) } },
                    ),
                )
            }
        }
    }

    private fun askSpectrumState() {
        hasSpectrum = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }

    override fun onStop() { super.onStop(); tap.release(); vm.compare(false); vm.cancelMeasure() }
}
