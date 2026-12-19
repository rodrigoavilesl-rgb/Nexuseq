package cl.nexus.eq.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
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
import cl.nexus.eq.presets.Preset
import cl.nexus.eq.presets.Presets
import cl.nexus.eq.nowplaying.Transport
import cl.nexus.eq.nowplaying.TransportState
import cl.nexus.eq.nowplaying.formatTime
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.roundToInt

@Composable
private fun Card(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier.fillMaxWidth().background(Nx.Surface, Nx.Shape).border(1.dp, Nx.Border, Nx.Shape).padding(12.dp),
    ) {
        Text(title, color = Nx.Muted, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium, letterSpacing = 1.sp)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

private fun fmt(v: Double) = (if (v > 0) "+" else "") + "%.1f".format(v)

@Composable
fun CurveCard(vm: EqViewModel) {
    Card("CURVA DE RESPUESTA") {
        val freqs = remember { EqMath.logGrid(160, 20.0, 20000.0) }
        val chain = vm.chain()
        val resp = EqMath.responseDb(chain, EqMath.DEFAULT_FS, freqs)
        Canvas(Modifier.fillMaxWidth().height(120.dp)) {
            val range = 15.0
            fun y(db: Double) = (size.height / 2 - (db.coerceIn(-range, range) / range) * (size.height / 2)).toFloat()
            for (db in listOf(-12, -6, 0, 6, 12)) {
                drawLine(if (db == 0) Nx.Muted else Nx.Border, Offset(0f, y(db.toDouble())), Offset(size.width, y(db.toDouble())), 1f)
            }
            val path = Path()
            resp.forEachIndexed { i, db ->
                val x = size.width * i / (resp.size - 1)
                if (i == 0) path.moveTo(x, y(db)) else path.lineTo(x, y(db))
            }
            drawPath(path, Nx.Orange, style = Stroke(width = 3f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            for (l in listOf("20", "100", "1k", "10k", "20k")) Text(l, color = Nx.Muted, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
        }
    }
}

@Composable
fun PresetCard(vm: EqViewModel) {
    val custom = vm.customPresets
    val categories = Presets.all.map { it.category }.distinct() + if (custom.isNotEmpty()) listOf("Mis presets") else emptyList()
    var selected by remember { mutableStateOf(Presets.all.firstOrNull { it.id == vm.presetId }?.category ?: categories.first()) }
    var saving by remember { mutableStateOf(false) }
    Card("PRESETS · ${Presets.all.size} DE FÁBRICA") {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (c in categories) {
                val on = c == selected
                Text(
                    c, color = if (on) Color.White else Nx.Muted, fontSize = 12.sp,
                    modifier = Modifier
                        .background(if (on) Nx.Orange else Nx.Bg, Nx.Shape)
                        .border(1.dp, if (on) Nx.Orange else Nx.Border, Nx.Shape)
                        .clickable { selected = c }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        val list: List<Preset> = if (selected == "Mis presets") custom else Presets.all.filter { it.category == selected }
        for (p in list) {
            val on = p.id == vm.presetId
            Row(
                Modifier.fillMaxWidth().padding(vertical = 2.dp)
                    .background(if (on) Nx.Orange.copy(alpha = 0.15f) else Nx.Bg, Nx.Shape)
                    .border(1.dp, if (on) Nx.Orange else Nx.Border, Nx.Shape)
                    .clickable { vm.selectPreset(p) }.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(p.name, color = Nx.Text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(p.description, color = Nx.Muted, fontSize = 11.sp)
                }
                if (selected == "Mis presets") TextButton(onClick = { vm.deleteCustom(p.id) }) { Text("BORRAR", color = Nx.Red, fontSize = 11.sp) }
            }
        }
        Spacer(Modifier.height(6.dp))
        TextButton(onClick = { saving = true }) { Text("GUARDAR CURVA ACTUAL COMO PRESET", color = Nx.Calypso, fontSize = 12.sp) }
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
fun AmpCard(vm: EqViewModel, peak: Float) {
    Card("AMPLIFICADOR") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${fmt(vm.ampDb)} dB", color = Nx.Orange, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Ganancia total ${fmt(vm.totalDb())} dB", color = Nx.Text, fontSize = 12.sp)
                Text("preamp ${fmt(vm.preampDb())} + amp ${fmt(vm.ampDb)}", color = Nx.Muted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
        }
        Slider(
            value = vm.ampDb.toFloat(), onValueChange = { vm.setAmp(it.toDouble()) },
            valueRange = 0f..MAX_AMP_DB.toFloat(), steps = 23,
            colors = SliderDefaults.colors(thumbColor = Nx.Orange, activeTrackColor = Nx.Orange, inactiveTrackColor = Nx.Border),
        )
        val dbfs = if (peak > 1e-5f) 20 * log10(peak.toDouble()) else -90.0
        val limiting = dbfs >= -1.15
        val color = when {
            limiting -> Nx.Red
            dbfs >= -6 -> Nx.Yellow
            else -> Nx.Calypso
        }
        Box(Modifier.fillMaxWidth().height(10.dp).background(Nx.Bg, Nx.Shape).border(1.dp, Nx.Border, Nx.Shape)) {
            val frac = ((dbfs + 60) / 60).coerceIn(0.0, 1.0).toFloat()
            Box(Modifier.fillMaxWidth(frac).height(10.dp).background(color, Nx.Shape))
        }
        Text(
            "PICO (REPRODUCTOR DE ARCHIVOS) ${"%.1f".format(dbfs)} dBFS" + if (limiting) " · LIMITADOR ACTUANDO" else "",
            color = if (limiting) Nx.Red else Nx.Muted, fontSize = 11.sp, fontFamily = FontFamily.Monospace,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Preamp automático", color = Nx.Text, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Switch(checked = vm.autoPreamp, onCheckedChange = { vm.changeAutoPreamp(it) })
        }
        if (!vm.autoPreamp) {
            Text("Preamp manual ${fmt(vm.manualPreampDb)} dB", color = Nx.Muted, fontSize = 11.sp)
            Slider(value = vm.manualPreampDb.toFloat(), onValueChange = { vm.setManualPreamp(it.toDouble()) }, valueRange = -12f..12f)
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
        drawLine(Nx.Border, Offset(cx, 0f), Offset(cx, size.height), 4f)
        drawLine(Nx.Muted, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1f)
        val ty = ((12 - value) / 24 * size.height).toFloat()
        drawLine(if (abs(value) < 0.05) Nx.Calypso else Nx.Orange, Offset(cx, size.height / 2), Offset(cx, ty), 6f)
        drawCircle(Nx.Text, 14f, Offset(cx, ty))
    }
}

private fun fromY(y: Float, h: Float): Double {
    val v = 12.0 - (y / h).coerceIn(0f, 1f) * 24.0
    return (v * 2).roundToInt() / 2.0
}

@Composable
fun ToneCard(vm: EqViewModel) {
    Card("TONO RÁPIDO · GRAVES, MEDIOS, AGUDOS") {
        @Composable
        fun row(label: String, hint: String, value: Double, onChange: (Double) -> Unit) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.width(92.dp)) {
                    Text(label, color = Nx.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(hint, color = Nx.Muted, fontSize = 9.sp)
                }
                Slider(
                    value = value.toFloat(), onValueChange = { onChange(it.toDouble()) },
                    valueRange = -12f..12f, steps = 47, modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(thumbColor = Nx.Orange, activeTrackColor = Nx.Orange, inactiveTrackColor = Nx.Border),
                )
                Text(fmt(value), color = if (value == 0.0) Nx.Muted else Nx.Orange, fontSize = 12.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.width(48.dp))
            }
        }
        row("Graves", "bombo, bajo", vm.bassDb) { vm.setBass(it) }
        row("Medios", "voces, guitarras", vm.midDb) { vm.setMid(it) }
        row("Agudos", "brillo, platillos", vm.trebleDb) { vm.setTreble(it) }
        TextButton(onClick = { vm.resetTone() }) { Text("RESTABLECER TONO", color = Nx.Calypso, fontSize = 12.sp) }
    }
}

@Composable
fun BandsCard(vm: EqViewModel) {
    Card("ECUALIZADOR · 10 BANDAS") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            EqMath.TEN_BANDS.forEachIndexed { i, f ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                    Text(fmt(vm.bandGains[i]), color = Nx.Muted, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                    VerticalFader(vm.bandGains[i], { vm.setBand(i, it) }, Modifier.fillMaxWidth().height(150.dp))
                    Text(if (f >= 1000) "${(f / 1000).toInt()}k" else "${f.toInt()}", color = Nx.Muted, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
            }
        }
        TextButton(onClick = { vm.resetBands() }) { Text("RESTABLECER BANDAS (ARRASTRA DESDE EL PUNTO BLANCO)", color = Nx.Calypso, fontSize = 12.sp) }
    }
}

@Composable
fun NowPlayingCard(state: TransportState?, transport: Transport?, hasAccess: Boolean, links: Int, diag: String, onOpenBattery: () -> Unit, onOpenAccess: () -> Unit, onOpenAudio: () -> Unit, onOpenAutoEq: () -> Unit, format: String, importMessage: String?) {
    Card("AHORA SUENA") {
        if (state != null && transport != null) {
            Text(state.source.uppercase(), color = Nx.Calypso, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            Text(state.title, color = Nx.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            if (state.artist.isNotBlank()) Text(state.artist, color = Nx.Muted, fontSize = 12.sp, maxLines = 1)
            var drag by remember { mutableStateOf<Float?>(null) }
            val dur = state.durationMs.coerceAtLeast(1L).toFloat()
            Slider(
                value = (drag ?: state.positionMs.toFloat()).coerceIn(0f, dur),
                onValueChange = { drag = it },
                onValueChangeFinished = { drag?.let { transport.onSeek(it.toLong()) }; drag = null },
                valueRange = 0f..dur,
                enabled = state.durationMs > 0,
                colors = SliderDefaults.colors(thumbColor = Nx.Orange, activeTrackColor = Nx.Orange, inactiveTrackColor = Nx.Border),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatTime((drag ?: state.positionMs.toFloat()).toLong()), color = Nx.Muted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                Text(if (state.durationMs > 0) formatTime(state.durationMs) else "--:--", color = Nx.Muted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                TextButton(onClick = transport.onPrev) { Text("◀◀ ANTERIOR", color = Nx.Orange, fontSize = 12.sp) }
                TextButton(onClick = transport.onPlayPause) { Text(if (state.playing) "PAUSA" else "PLAY", color = Nx.Orange, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                TextButton(onClick = transport.onNext) { Text("SIGUIENTE ▶▶", color = Nx.Orange, fontSize = 12.sp) }
            }
            Text(format, color = Nx.Calypso, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
        } else {
            Text("Nada reproduciéndose", color = Nx.Muted, fontSize = 13.sp)
        }
        if (!hasAccess) {
            TextButton(onClick = onOpenAccess) { Text("DAR ACCESO PARA VER Y CONTROLAR SPOTIFY", color = Nx.Yellow, fontSize = 12.sp) }
            Text("Se abre «Acceso a notificaciones»: activa NEXUS.EQ.", color = Nx.Muted, fontSize = 10.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = onOpenAudio) { Text("ABRIR AUDIOS", color = Nx.Orange, fontSize = 12.sp) }
            TextButton(onClick = onOpenAutoEq) { Text("IMPORTAR AUTOEQ", color = Nx.Calypso, fontSize = 12.sp) }
        }
        importMessage?.let { Text(it, color = Nx.Yellow, fontSize = 11.sp) }
        val linkColor = if (links > 0) Nx.Calypso else Nx.Muted
        Text(
            "ENLACE CON SPOTIFY: " + if (links > 0) "$links sesión(es) enganchada(s)" else "en espera (reproduce algo en Spotify)",
            color = linkColor, fontSize = 11.sp, fontFamily = FontFamily.Monospace,
        )
        Text("Último evento: $diag", color = Nx.Muted, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
        TextButton(onClick = onOpenBattery) { Text("QUITAR RESTRICCIÓN DE BATERÍA", color = Nx.Yellow, fontSize = 12.sp) }
        Text("Spotify › Configuración › Calidad del audio › Ecualizador › NEXUS.EQ", color = Nx.Muted, fontSize = 10.sp)
    }
}

@UnstableApi
@Composable
fun EqScreen(
    vm: EqViewModel, peak: Float, format: String,
    state: TransportState?, transport: Transport?, hasAccess: Boolean, links: Int, diag: String, onOpenBattery: () -> Unit,
    onOpenAccess: () -> Unit, onOpenAudio: () -> Unit, onOpenAutoEq: () -> Unit,
) {
    Column(Modifier.fillMaxSize().background(Nx.Bg).verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("NEXUS.EQ", color = Nx.Orange, fontSize = 22.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.width(8.dp))
            Text("v" + cl.nexus.eq.BuildConfig.VERSION_NAME + if (cl.nexus.eq.BuildConfig.NOW_PLAYING) "" else " lite", color = Nx.Muted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
        }
        NowPlayingCard(state, transport, hasAccess, links, diag, onOpenBattery, onOpenAccess, onOpenAudio, onOpenAutoEq, format, vm.importMessage)
        CurveCard(vm)
        PresetCard(vm)
        ToneCard(vm)
        AmpCard(vm, peak)
        BandsCard(vm)
    }
}
