package cl.nexus.eq

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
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
import cl.nexus.eq.nowplaying.NowPlayingController
import cl.nexus.eq.nowplaying.Transport
import cl.nexus.eq.nowplaying.TransportState
import cl.nexus.eq.system.SystemEqBridge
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        np = NowPlayingController(this)
        if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        setContent {
            NexusTheme {
                var peak by remember { mutableStateOf(0f) }
                var format by remember { mutableStateOf("—") }
                var state by remember { mutableStateOf<TransportState?>(null) }
                var useExternal by remember { mutableStateOf(false) }
                var hasAccess by remember { mutableStateOf(false) }
                var links by remember { mutableStateOf(0) }
                LaunchedEffect(Unit) {
                    while (true) {
                        peak = vm.engine.eq.peakMeter
                        format = vm.engine.eq.format
                        hasAccess = if (BuildConfig.NOW_PLAYING) np.hasAccess() else true
                        links = SystemEqBridge.sessionCount
                        val ext = if (BuildConfig.NOW_PLAYING) np.poll() else null
                        val local = localState()
                        // La fuente externa manda si suena, o si no hay archivo local reproduciéndose.
                        useExternal = ext != null && (ext.playing || local?.playing != true)
                        state = if (useExternal) ext else local
                        delay(500)
                    }
                }
                EqScreen(
                    vm, peak, format, state,
                    transport = if (state == null) null else if (useExternal) np.transport() else localTransport(),
                    hasAccess = hasAccess, links = links,
                    onOpenAccess = { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
                    onOpenAudio = { pickAudio.launch(arrayOf("audio/*")) },
                    onOpenAutoEq = { pickText.launch(arrayOf("text/*", "application/octet-stream")) },
                )
            }
        }
    }
}
