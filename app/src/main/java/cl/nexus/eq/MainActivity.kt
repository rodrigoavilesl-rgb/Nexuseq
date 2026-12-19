package cl.nexus.eq

import android.Manifest
import android.net.Uri
import android.os.Build
import android.os.Bundle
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
import cl.nexus.eq.ui.EqScreen
import cl.nexus.eq.ui.EqViewModel
import cl.nexus.eq.ui.NexusTheme
import kotlinx.coroutines.delay

@UnstableApi
class MainActivity : ComponentActivity() {
    private val vm: EqViewModel by viewModels()

    private val pickAudio = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? -> uri?.let { vm.playFile(it) } }
    private val pickText = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let { u ->
            val text = runCatching { contentResolver.openInputStream(u)?.bufferedReader()?.use { it.readText() } }.getOrNull()
            if (text != null) vm.importAutoEq(text)
        }
    }
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        setContent {
            NexusTheme {
                var peak by remember { mutableStateOf(0f) }
                var format by remember { mutableStateOf("—") }
                var playing by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                    while (true) {
                        peak = vm.engine.eq.peakMeter
                        format = vm.engine.eq.format
                        playing = vm.engine.player.isPlaying
                        delay(80)
                    }
                }
                EqScreen(
                    vm, peak, format, playing,
                    onOpenAudio = { pickAudio.launch(arrayOf("audio/*")) },
                    onOpenAutoEq = { pickText.launch(arrayOf("text/*", "application/octet-stream")) },
                    onToggle = { val p = vm.engine.player; if (p.isPlaying) p.pause() else p.play() },
                )
            }
        }
    }
}
