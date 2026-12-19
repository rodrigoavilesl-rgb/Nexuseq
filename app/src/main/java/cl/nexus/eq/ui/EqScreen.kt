package cl.nexus.eq.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import cl.nexus.eq.dsp.EqMath
import cl.nexus.eq.nowplaying.Transport
import cl.nexus.eq.nowplaying.TransportState
import cl.nexus.eq.nowplaying.formatTime
import cl.nexus.eq.presets.Preset
import cl.nexus.eq.presets.Presets
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.roundToInt

/** Curva de respuesta con trazo de fuego, halo y relleno. */
@Composable
private fun CurveMini(vm: EqViewModel) {
    val freqs = remember { EqMath.logGrid(160, 20.0, 20000.0) }
    val resp = EqMath.responseDb(vm.chain(), EqMath.DEFAULT_FS, freqs)
    Canvas(Modifier.fillMaxWidth().height(86.dp)) {
        val range = 15.0
        fun y(db: Double) = (size.height / 2 - (db.coerceIn(-range, range) / range) * (size.height / 2)).toFloat()
        for (db in listOf(-12, -6, 0, 6, 12)) {
            drawLine(if (db == 0) Nx.SteelHi else Nx.SteelLo, Offset(0f, y(db.toDouble())), Offset(size.width, y(db.toDouble())), if (db == 0) 1.5f else 1f)
        }
        val line = Path()
        val fill = Path()
        resp.forEachIndexed { i, db ->
            val x = size.width * i / (resp.size - 1)
            if (i == 0) { line.moveTo(x, y(db)); fill.moveTo(x, y(0.0)); fill.lineTo(x, y(db)) } else { line.lineTo(x, y(db)); fill.lineTo(x, y(db)) }
        }
        fill.lineTo(size.width, y(0.0)); fill.close()
        drawPath(fill, Brush.verticalGradient(listOf(Nx.Orange.copy(alpha = 0.35f), Color.Transparent)))
        drawPath(line, Nx.Orange.copy(alpha = 0.30f), style = Stroke(width = 9f))
        drawPath(line, Nx.Fire, style = Stroke(width = 3.5f))
    }
}

@Composable
private fun Header(vm: EqViewModel, links: Int, hasSignal: Boolean) {
    Panel(null, Modifier.statusBarsPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FlameLogo(34.dp)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    MetalText("NEXUS", 22)
                    FireText(".EQ", 22)
                }
                Mono("v" + cl.nexus.eq.BuildConfig.VERSION_NAME + if (cl.nexus.eq.BuildConfig.NOW_PLAYING) "" else " · lite")
            }
            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Mono(if (links > 0) "SPOTIFY ENLAZADO" else "EN ESPERA", if (links > 0) Nx.Calypso else Nx.Yellow, 10)
                    Led(if (links > 0) Nx.Calypso else Nx.Yellow, on = links > 0 || hasSignal, size = 7.dp)
                }
                val total = vm.totalDb()
                Text("${fmt(total)} dB", color = if (total > 6) Nx.Yellow else Nx.Text, fontSize = 20.sp, fontWeight = FontWeight.Black)
                Mono("GANANCIA TOTAL", Nx.Muted, 9)
            }
        }
        Spacer(Modifier.height(6.dp))
        CurveMini(vm)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            for (l in listOf("20", "100", "1k", "10k", "20k")) Mono(l, Nx.Muted, 9)
        }
    }
}

private val TABS = listOf("AHORA", "PRESETS", "MEZCLA", "BANDAS")

@Composable
private fun TabBar(selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Nx.PanelTop, Nx.Bg))).navigationBarsPadding(),
    ) {
        TABS.forEachIndexed { i, t ->
            val on = i == selected
            Column(
                Modifier.weight(1f).clickable { onSelect(i) }.padding(top = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.fillMaxWidth().height(3.dp).background(if (on) Nx.Fire else Brush.horizontalGradient(listOf(Nx.SteelLo, Nx.SteelLo))))
                Spacer(Modifier.height(10.dp))
                Text(t, color = if (on) Nx.Yellow else Nx.Muted, fontSize = 12.sp, fontWeight = if (on) FontWeight.Black else FontWeight.Medium, fontFamily = FontFamily.Monospace, letterSpacing = 1.sp)
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
fun PresetsTab(vm: EqViewModel) {
    val custom = vm.customPresets
    val categories = Presets.all.map { it.category }.distinct() + if (custom.isNotEmpty()) listOf("Mis presets") else emptyList()
    var selected by remember { mutableStateOf(Presets.all.firstOrNull { it.id == vm.presetId }?.category ?: categories.first()) }
    var saving by remember { mutableStateOf(false) }
    Panel("PRESETS · ${Presets.all.size} DE FÁBRICA") {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (c in categories) Chip(c, c == selected) { selected = c }
        }
        Spacer(Modifier.height(10.dp))
        val list: List<Preset> = if (selected == "Mis presets") custom else Presets.all.filter { it.category == selected }
        for (p in list) {
            val on = p.id == vm.presetId
            Row(
                Modifier.fillMaxWidth().padding(vertical = 3.dp)
                    .background(if (on) Brush.horizontalGradient(listOf(Nx.Red.copy(alpha = 0.35f), Nx.Orange.copy(alpha = 0.10f))) else Brush.verticalGradient(listOf(Nx.PanelTop, Nx.PanelBottom)), Nx.Shape)
                    .clickable { vm.selectPreset(p) }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(3.dp).height(30.dp).background(if (on) Nx.FireV else Brush.verticalGradient(listOf(Nx.SteelLo, Nx.SteelLo))))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.name, color = if (on) Nx.Yellow else Nx.Text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(p.description, color = Nx.Muted, fontSize = 11.sp)
                }
                if (selected == "Mis presets") TextButton(onClick = { vm.deleteCustom(p.id) }) { Text("BORRAR", color = Nx.Red, fontSize = 11.sp) }
                else if (on) { Led(Nx.Orange, size = 7.dp) }
            }
        }
        Spacer(Modifier.height(8.dp))
        MetalButton("GUARDAR CURVA ACTUAL COMO PRESET", { saving = true }, Modifier.fillMaxWidth(), accent = Nx.Calypso)
    }
    if (saving) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { saving = false },
            title = { Text("Nombre del preset") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { if (vm.saveCurrentAsPreset(name)) { saving = false; selected = "Mis presets" } }) { Text("GUARDAR") } },
            dismissButton = { TextButton(onClick = { saving = false }) { Text("CANCELAR") } },
        )
    }
}

@Composable
fun ToneCard(vm: EqViewModel) {
    Panel("TONO RÁPIDO · GRAVES, MEDIOS, AGUDOS") {
        @Composable
        fun row(label: String, hint: String, value: Double, onChange: (Double) -> Unit) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.width(92.dp)) {
                    Text(label, color = Nx.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(hint, color = Nx.Muted, fontSize = 9.sp)
                }
                Slider(
                    value = value.toFloat(), onValueChange = { onChange(it.toDouble()) },
                    valueRange = -12f..12f, steps = 47, modifier = Modifier.weight(1f), colors = fireSliderColors(),
                )
                Text(fmt(value), color = if (value == 0.0) Nx.Muted else Nx.Yellow, fontSize = 12.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.width(48.dp))
            }
        }
        row("Graves", "bombo, bajo", vm.bassDb) { vm.setBass(it) }
        row("Medios", "voces, guitarras", vm.midDb) { vm.setMid(it) }
        row("Agudos", "brillo, platillos", vm.trebleDb) { vm.setTreble(it) }
        Spacer(Modifier.height(4.dp))
        MetalButton("RESTABLECER TONO", { vm.resetTone() }, accent = Nx.Calypso)
    }
}

@Composable
fun SpaceCard(vm: EqViewModel) {
    Panel("FIESTA · ESTÉREO Y GRAVES") {
        MetalButton("MODO FIESTA", { vm.partyMode() }, Modifier.fillMaxWidth(), primary = true)
        Spacer(Modifier.height(8.dp))
        @Composable
        fun row(label: String, hint: String, v: Int, onChange: (Int) -> Unit) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.width(92.dp)) {
                    Text(label, color = Nx.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(hint, color = Nx.Muted, fontSize = 9.sp)
                }
                Slider(value = v.toFloat(), onValueChange = { onChange(it.roundToInt()) }, valueRange = 0f..100f, modifier = Modifier.weight(1f), colors = fireSliderColors())
                Text("$v%", color = if (v == 0) Nx.Muted else Nx.Yellow, fontSize = 12.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.width(48.dp))
            }
        }
        row("Estéreo", "amplitud (Spotify)", vm.spacePct) { vm.setSpace(it) }
        row("Bass boost", "graves profundos", vm.bassBoostPct) { vm.setBassBoost(it) }
        Mono("Depende del celular: si el último evento (pestaña AHORA) dice estéreo=no, tu equipo no lo ofrece para Bluetooth.", Nx.Muted, 10)
    }
}

@Composable
fun AmpCard(vm: EqViewModel, peak: Float) {
    Panel("AMPLIFICADOR") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FireText("${fmt(vm.ampDb)} dB", 32)
            Spacer(Modifier.width(14.dp))
            Column {
                Text("Ganancia total ${fmt(vm.totalDb())} dB", color = Nx.Text, fontSize = 12.sp)
                Mono("preamp ${fmt(vm.preampDb())} + amp ${fmt(vm.ampDb)}")
            }
        }
        Slider(
            value = vm.ampDb.toFloat(), onValueChange = { vm.setAmp(it.toDouble()) },
            valueRange = 0f..MAX_AMP_DB.toFloat(), steps = 23, colors = fireSliderColors(),
        )
        val dbfs = if (peak > 1e-5f) 20 * log10(peak.toDouble()) else -90.0
        val limiting = meterZone(dbfs) == MeterZone.HOT
        SegmentMeter(dbfs)
        Spacer(Modifier.height(4.dp))
        Mono(
            "PICO (REPRODUCTOR DE ARCHIVOS) ${"%.1f".format(dbfs)} dBFS" + if (limiting) " · LIMITADOR ACTUANDO" else "",
            if (limiting) Nx.Red else Nx.Muted,
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Preamp automático", color = Nx.Text, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Switch(
                checked = vm.autoPreamp, onCheckedChange = { vm.changeAutoPreamp(it) },
                colors = SwitchDefaults.colors(checkedTrackColor = Nx.Orange, checkedThumbColor = Nx.Yellow, uncheckedTrackColor = Nx.SteelLo, uncheckedThumbColor = Nx.SteelHi, uncheckedBorderColor = Nx.SteelHi),
            )
        }
        if (!vm.autoPreamp) {
            Text("Preamp manual ${fmt(vm.manualPreampDb)} dB", color = Nx.Muted, fontSize = 11.sp)
            Slider(value = vm.manualPreampDb.toFloat(), onValueChange = { vm.setManualPreamp(it.toDouble()) }, valueRange = -12f..12f, colors = fireSliderColors())
        }
    }
}

/**
 * Fader vertical ±12 dB (paso 0.5 dB). Solo se agarra cerca del pulgar: el resto del área
 * no consume el gesto, así la pantalla se puede desplazar sin mover las bandas por accidente.
 */
@Composable
private fun VerticalFader(value: Double, onChange: (Double) -> Unit, modifier: Modifier = Modifier) {
    val current by rememberUpdatedState(value)
    Canvas(
        modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val h = size.height.toFloat()
                val thumbY = ((12 - current) / 24 * h).toFloat()
                if (abs(down.position.y - thumbY) > 44.dp.toPx()) return@awaitEachGesture
                down.consume()
                drag(down.id) { change ->
                    change.consume()
                    onChange(fromY(change.position.y, h))
                }
            }
        },
    ) {
        val cx = size.width / 2
        drawLine(Nx.SteelLo, Offset(cx, 0f), Offset(cx, size.height), 6f)
        drawLine(Nx.SteelHi, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1f)
        val ty = ((12 - value) / 24 * size.height).toFloat()
        if (abs(value) >= 0.05) {
            drawLine(Brush.verticalGradient(listOf(Nx.Yellow, Nx.Red), startY = minOf(ty, size.height / 2), endY = maxOf(ty, size.height / 2)), Offset(cx, size.height / 2), Offset(cx, ty), 7f)
        }
        drawCircle(Brush.radialGradient(listOf(Nx.Orange.copy(alpha = 0.5f), Color.Transparent), Offset(cx, ty), 26f), 26f, Offset(cx, ty))
        drawCircle(Nx.Metal, 13f, Offset(cx, ty))
        drawCircle(if (abs(value) < 0.05) Nx.Calypso else Nx.Orange, 5f, Offset(cx, ty))
    }
}

private fun fromY(y: Float, h: Float): Double {
    val v = 12.0 - (y / h).coerceIn(0f, 1f) * 24.0
    return (v * 2).roundToInt() / 2.0
}

@Composable
fun BandsCard(vm: EqViewModel) {
    Panel("ECUALIZADOR AVANZADO · 10 BANDAS") {
        Text("Opcional: para ajuste fino. Con Graves/Medios/Agudos y un preset normalmente basta.", color = Nx.Muted, fontSize = 11.sp)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            EqMath.TEN_BANDS.forEachIndexed { i, f ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                    Mono(fmt(vm.bandGains[i]), Nx.Muted, 9)
                    VerticalFader(vm.bandGains[i], { vm.setBand(i, it) }, Modifier.fillMaxWidth().height(180.dp))
                    Mono(if (f >= 1000) "${(f / 1000).toInt()}k" else "${f.toInt()}", Nx.Muted, 10)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        MetalButton("RESTABLECER BANDAS", { vm.resetBands() }, accent = Nx.Calypso)
        Mono("Arrastra desde el punto del fader.", Nx.Muted, 10, Modifier.padding(top = 4.dp))
    }
}

@Composable
fun NowPlayingCard(state: TransportState?, transport: Transport?, format: String) {
    Panel("AHORA SUENA") {
        if (state != null && transport != null) {
            Mono(state.source.uppercase(), Nx.Calypso, 10)
            Text(state.title, color = Nx.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            if (state.artist.isNotBlank()) Text(state.artist, color = Nx.Muted, fontSize = 12.sp, maxLines = 1)
            var drag by remember { mutableStateOf<Float?>(null) }
            val dur = state.durationMs.coerceAtLeast(1L).toFloat()
            Slider(
                value = (drag ?: state.positionMs.toFloat()).coerceIn(0f, dur),
                onValueChange = { drag = it },
                onValueChangeFinished = { drag?.let { transport.onSeek(it.toLong()) }; drag = null },
                valueRange = 0f..dur, enabled = state.durationMs > 0, colors = fireSliderColors(),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Mono(formatTime((drag ?: state.positionMs.toFloat()).toLong()))
                Mono(if (state.durationMs > 0) formatTime(state.durationMs) else "--:--")
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetalButton("◀◀", transport.onPrev, Modifier.weight(1f))
                MetalButton(if (state.playing) "PAUSA" else "PLAY", transport.onPlayPause, Modifier.weight(2f), primary = true)
                MetalButton("▶▶", transport.onNext, Modifier.weight(1f))
            }
            Spacer(Modifier.height(6.dp))
            Mono(format, Nx.Calypso, 10)
        } else {
            Text("Nada reproduciéndose", color = Nx.Muted, fontSize = 14.sp)
            Mono("Pon música en Spotify o abre un archivo.", Nx.Muted, 10)
        }
    }
}

@UnstableApi
@Composable
fun EqScreen(
    vm: EqViewModel, peak: Float, format: String,
    state: TransportState?, transport: Transport?, hasAccess: Boolean, links: Int, diag: String, onOpenBattery: () -> Unit,
    onOpenAccess: () -> Unit, onOpenAudio: () -> Unit, onOpenAutoEq: () -> Unit,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val signal = peak > 1e-5f
    Column(Modifier.fillMaxSize().metalBackground()) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) { Header(vm, links, signal) }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (tab) {
                0 -> {
                    NowPlayingCard(state, transport, format)
                    if (!hasAccess) MetalButton("ABRIR ACCESO A NOTIFICACIONES", onOpenAccess, Modifier.fillMaxWidth(), accent = Nx.Yellow)
                    Panel("ENLACE · ARCHIVOS · AUTOEQ") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Led(if (links > 0) Nx.Calypso else Nx.Yellow, on = true, size = 8.dp)
                            Spacer(Modifier.width(4.dp))
                            Mono(
                                "SPOTIFY: " + if (links > 0) "$links sesión(es) enganchada(s)" else "en espera (reproduce algo en Spotify)",
                                if (links > 0) Nx.Calypso else Nx.Muted, 11,
                            )
                        }
                        Mono("Último evento: $diag", Nx.Muted, 10, Modifier.padding(top = 4.dp))
                        Mono("Spotify › Configuración › Calidad del audio › Ecualizador › NEXUS.EQ", Nx.Muted, 10, Modifier.padding(top = 4.dp, bottom = 10.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetalButton("ABRIR AUDIOS", onOpenAudio, Modifier.weight(1f), primary = true)
                            MetalButton("IMPORTAR AUTOEQ", onOpenAutoEq, Modifier.weight(1f), accent = Nx.Calypso)
                        }
                        Spacer(Modifier.height(8.dp))
                        MetalButton("QUITAR RESTRICCIÓN DE BATERÍA", onOpenBattery, Modifier.fillMaxWidth(), accent = Nx.Yellow)
                        vm.importMessage?.let { Mono(it, Nx.Yellow, 11, Modifier.padding(top = 6.dp)) }
                    }
                }
                1 -> PresetsTab(vm)
                2 -> { SpaceCard(vm); ToneCard(vm); AmpCard(vm, peak) }
                else -> BandsCard(vm)
            }
            Spacer(Modifier.height(4.dp))
        }
        TabBar(tab) { tab = it }
    }
}
