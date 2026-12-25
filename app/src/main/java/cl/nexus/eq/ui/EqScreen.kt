package cl.nexus.eq.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import cl.nexus.eq.BuildConfig
import cl.nexus.eq.dsp.DacFilter
import cl.nexus.eq.dsp.EqMath
import cl.nexus.eq.dsp.FilterSpec
import cl.nexus.eq.nowplaying.Transport
import cl.nexus.eq.nowplaying.TransportState
import cl.nexus.eq.nowplaying.formatTime
import cl.nexus.eq.presets.Preset
import cl.nexus.eq.presets.Presets
import cl.nexus.eq.system.Dynamics
import cl.nexus.eq.system.EngineCheck
import cl.nexus.eq.system.RouteKind
import cl.nexus.eq.system.SoundRepo
import cl.nexus.eq.system.SpeakerBook
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** Lo que la pantalla necesita saber del exterior, refrescado por MainActivity. */
data class Outside(
    val links: Int = 0, val engineBands: Int = 0, val attenuationDb: Double = 0.0, val event: String = "",
    val format: String = "—", val hasNotifAccess: Boolean = true, val hasSpectrum: Boolean = false,
    val track: TransportState? = null, val transport: Transport? = null,
)

class Actions(
    val openAudio: () -> Unit, val openAutoEq: () -> Unit, val battery: () -> Unit, val notifAccess: () -> Unit, val wakeSpectrum: () -> Unit, val openSpotify: () -> Unit,
)

private enum class Tab(val label: String) {
    PUENTE("Puente"), SONIDOS("Sonidos"), FORJA("Forja"), ORGANO("Órgano"), PARLANTES("Parlantes"), TALLER("Taller");
    /** Lo avanzado vive dentro del Taller. */
    val inWorkshop get() = this == FORJA || this == ORGANO || this == PARLANTES
}

@UnstableApi
@Composable
fun EqScreen(vm: EqViewModel, out: Outside, levels: () -> FloatArray, act: Actions, animate: Boolean = true, showGates: Boolean = true, gateAt: Float = -1f, startTab: Int = 0) {
    var tab by rememberSaveable { mutableIntStateOf(startTab) }
    fun go(t: Tab) { tab = t.ordinal }
    val now = Tab.entries[tab]
    // Las puertas son parte del ritual: solo aparecen si la nave está apagada.
    val gates = remember { Animatable(if (gateAt >= 0f) gateAt else if (showGates && animate && vm.stage == 0) 0f else 1f) }
    LaunchedEffect(Unit) { if (gateAt < 0f && gates.value < 1f) { delay(500); gates.animateTo(1f, tween(1000, easing = FastOutSlowInEasing)) } }
    BackHandler(now != Tab.PUENTE) { go(if (now.inWorkshop) Tab.TALLER else Tab.PUENTE) }
    Box(Modifier.fillMaxSize().crypt()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            if (now.inWorkshop) TextButton(onClick = { go(Tab.TALLER) }, Modifier.padding(start = 6.dp)) { Say("‹ Taller", Nx.Candle, 16, bold = true) }
            Box(Modifier.weight(1f)) {
                when (now) {
                    Tab.PUENTE -> PuenteTab(vm, out, levels, act, animate, { go(Tab.SONIDOS) }, { go(Tab.PARLANTES) })
                    Tab.SONIDOS -> SonidosTab(vm) { go(Tab.PUENTE) }
                    Tab.FORJA -> ForjaTab(vm, out)
                    Tab.ORGANO -> OrganoTab(vm)
                    Tab.PARLANTES -> ParlantesTab(vm, out, act)
                    Tab.TALLER -> TallerTab(vm, out, act) { go(it) }
                }
            }
            TabRail(if (now.inWorkshop) Tab.TALLER else now) { go(it) }
        }
        if (gates.value < 1f) IronGates({ gates.value }, Modifier.fillMaxSize().pointerInput(Unit) { awaitEachGesture { awaitFirstDown() } })
    }
}

@Composable
private fun TabRail(sel: Tab, onSelect: (Tab) -> Unit) {
    Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Nx.IronHi, Nx.IronLo))).background(Nx.Grain)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Nx.BrassEdge))
        Row(Modifier.fillMaxWidth().navigationBarsPadding()) {
            for (t in listOf(Tab.PUENTE, Tab.SONIDOS, Tab.TALLER)) {
                val on = t == sel
                Column(
                    Modifier.weight(1f).selectable(on, role = Role.Tab) { onSelect(t) }.padding(top = 8.dp, bottom = 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Canvas(Modifier.size(30.dp)) { sigil(t, if (on) Nx.Candle else Nx.Ash, on) }
                    Say(t.label, if (on) Nx.Candle else Nx.Ash, 15, bold = on, lines = 1)
                }
            }
        }
    }
}

private fun DrawScope.sigil(t: Tab, c: Color, on: Boolean) {
    val w = size.width; val st = Stroke(2.dp.toPx())
    if (on) drawCircle(Brush.radialGradient(listOf(Nx.Ember.copy(alpha = 0.5f), Color.Transparent), center, w * 0.75f), w * 0.75f)
    when (t) {
        Tab.PUENTE -> { drawPath(archPath(Rect(w * .2f, w * .06f, w * .8f, w * .94f)), c, style = st); drawCircle(c, w * .13f, Offset(w / 2, w * .46f), style = st) }
        Tab.SONIDOS -> { drawRect(c, Offset(w * .16f, w * .14f), Size(w * .68f, w * .72f), style = st); drawLine(c, Offset(w * .5f, w * .14f), Offset(w * .5f, w * .86f), st.width); for (y in listOf(.36f, .52f)) { drawLine(c, Offset(w * .26f, w * y), Offset(w * .41f, w * y), st.width); drawLine(c, Offset(w * .59f, w * y), Offset(w * .74f, w * y), st.width) } }
        Tab.FORJA, Tab.TALLER -> { gear(center, w * .42f, 9, 0f, c, st.width); drawCircle(c, w * .13f, center, style = st) }
        Tab.PARLANTES -> { drawRect(c, Offset(w * .22f, w * .06f), Size(w * .56f, w * .88f), style = st); drawCircle(c, w * .17f, Offset(w / 2, w * .64f), style = st); drawCircle(c, w * .07f, Offset(w / 2, w * .28f), style = st) }
        Tab.ORGANO -> for ((i, y) in listOf(.44f, .24f, .08f, .24f, .44f).withIndex()) { val x = w * (.12f + i * .19f); drawLine(c, Offset(x, w * y), Offset(x, w * .92f), 3.2.dp.toPx()) }
    }
}

// ── Nave ────────────────────────────────────────────────────────────────────

private val shapeFreqs = EqMath.logGrid(SPECTRUM_BANDS, 45.0, 15000.0)

/** Cuatro sistemas en orden y un solo botón que siempre dice el paso siguiente. */
@UnstableApi
@Composable
private fun PuenteTab(vm: EqViewModel, out: Outside, levels: () -> FloatArray, act: Actions, animate: Boolean, goSounds: () -> Unit, goSpeaker: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val chain = remember(vm.s) { vm.s.chain() }
    val shape = remember(chain) { EqMath.responseDb(chain, EqMath.DEFAULT_FS, shapeFreqs).let { r -> FloatArray(r.size) { ((r[it] + 12) / 24).coerceIn(0.0, 1.0).toFloat() } } }
    val linked = out.links > 0 || (out.track?.source == "Archivo local" && out.track.playing)
    val on = vm.stage == SoundRepo.FULL
    val light by animateFloatAsState(vm.stage / 4f, tween(if (animate) 700 else 0), label = "luz")
    LaunchedEffect(vm.stage) { if (vm.igniting) haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val hero = (maxHeight * 0.40f).coerceIn(200.dp, 400.dp)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Box {
                CathedralFacade(levels, shape, animate, Modifier.fillMaxWidth().height(hero).drawWithContent {
                    drawContent(); drawRect(Nx.Void.copy(alpha = 0.80f * (1f - light)))
                }.semantics { contentDescription = if (on) "Nave encendida, el vitral sigue la música" else "Nave apagada" })
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Gothic("Nexus", 30, Modifier.weight(1f))
                    if (on && !vm.igniting) TextButton(onClick = vm::shutDown) { Say("Apagar", Nx.Ash, 15, bold = true) }
                }
                if (!out.hasSpectrum && on) TextButton(onClick = act.wakeSpectrum, Modifier.align(Alignment.BottomCenter)) { Say("Dar vida al vitral", Nx.Candle, 15, bold = true) }
            }
            Column(Modifier.padding(horizontal = 12.dp).padding(top = 10.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.fillMaxWidth().ironPlate().padding(horizontal = 6.dp, vertical = 8.dp)) {
                    Station("I", "Enlace", if (out.links > 0) "Spotify conectado" else if (linked) "Tu archivo" else "Esperando música", linked && vm.stage >= 1, !linked, null)
                    Station("II", "Parlante", vm.speaker.name + if (vm.speaker.calibration.isNotEmpty() && vm.speaker.calibrated) ", calibrado" else "", vm.stage >= 2, false, goSpeaker)
                    Station("III", "Sonido", vm.s.presetName, vm.stage >= 3, false, goSounds)
                    Station("IV", "Fuerza", FORCES.minBy { abs(it.first - vm.s.strength) }.second, vm.stage >= 4, false, null)
                    Box(Modifier.padding(start = 58.dp, end = 10.dp, bottom = 6.dp)) {
                        Levers(FORCES, FORCES.minBy { abs(it.first - vm.s.strength) }.first) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); vm.setStrength(it) }
                    }
                }
                when {
                    vm.igniting -> Banner(CALLS[vm.stage.coerceIn(1, 4) - 1])
                    !linked && !on -> { ForgeButton("Paso 1: abrir Spotify", act.openSpotify, Modifier.fillMaxWidth().height(64.dp), Face.BRASS); LinkHelp(act) }
                    !on -> HoldToIgnite(vm::ignite)
                    linked -> Box(Modifier.clip(Nx.Cut).border(1.dp, Nx.BrassEdge, Nx.Cut)) { CompareBar(vm) }
                    else -> { ForgeButton("Encendida. Pon música en Spotify", act.openSpotify, Modifier.fillMaxWidth().height(64.dp), Face.BRASS); LinkHelp(act) }
                }
                if (out.track != null) TrackPlate(out, act)
            }
        }
    }
}

private val FORCES = listOf(70 to "Suave", 100 to "Normal", 150 to "Brutal")
private val CALLS = listOf("Enlace estable", "Parlante en línea", "Sonido cargado", "Fuerza total")

/** Un sistema de la secuencia: número en su lámpara, nombre y estado. */
@Composable
private fun Station(num: String, name: String, value: String, lit: Boolean, waiting: Boolean, onTap: (() -> Unit)?) {
    val glow by animateFloatAsState(if (lit) 1f else 0f, tween(450), label = num)
    Row(
        Modifier.fillMaxWidth().then(if (onTap != null) Modifier.clickable(role = Role.Button, onClick = onTap) else Modifier).padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2
                if (glow > 0) drawCircle(Brush.radialGradient(listOf(Nx.Ember.copy(alpha = 0.7f * glow), Color.Transparent), center, r * 1.25f), r * 1.25f)
                gear(center, r * 0.92f, 10, glow * 0.6f, lerp(Nx.IronLo, Nx.Brass, glow)); gear(center, r * 0.92f, 10, glow * 0.6f, if (waiting) Nx.Candle else Nx.Brass, 1.5.dp.toPx())
                drawCircle(lerp(Color(0xFF0B090D), Nx.Candle, glow), r * 0.60f)
            }
            Carved(num, if (glow > 0.5f) Nx.Void else if (waiting) Nx.Candle else Nx.Ash, 14)
        }
        Spacer(Modifier.width(10.dp))
        Say(name, Nx.Ash, 15, Modifier.width(74.dp), lines = 1)
        Say(value, if (lit) Nx.BrassHi else if (waiting) Nx.Candle else Nx.Bone, 18, Modifier.weight(1f), bold = true, lines = 1)
        if (onTap != null) Say("Cambiar", Nx.Candle, 14, bold = true)
    }
}

@Composable
private fun Banner(text: String) = Box(Modifier.fillMaxWidth().height(64.dp).clip(Nx.Cut).background(Nx.WaxFace).border(1.dp, Nx.BloodHi, Nx.Cut), contentAlignment = Alignment.Center) {
    Gothic(text, 28, brush = Brush.verticalGradient(listOf(Color.White, Nx.BrassHi)))
}

/** Palanca de encendido: hay que sostenerla hasta llenarla. Con lector de pantalla basta un toque. */
@Composable
private fun HoldToIgnite(onFire: () -> Unit) {
    val fire by rememberUpdatedState(onFire)
    val haptic = LocalHapticFeedback.current
    val fill = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    Box(
        Modifier.fillMaxWidth().height(64.dp).clip(Nx.Cut).background(Brush.verticalGradient(listOf(Nx.IronHi, Nx.IronLo))).background(Nx.Grain)
            .drawBehind { drawRect(Brush.horizontalGradient(listOf(Nx.Blood, Nx.Ember, Nx.Candle), 0f, size.width), size = Size(size.width * fill.value, size.height)) }
            .border(1.5.dp, Nx.BrassEdge, Nx.Cut)
            .semantics { role = Role.Button; contentDescription = "Encender"; onClick("encender") { fire(); true } }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val job = scope.launch { fill.animateTo(1f, tween(900, easing = LinearEasing)); haptic.performHapticFeedback(HapticFeedbackType.LongPress); fire() }
                    waitForUpOrCancellation()
                    if (fill.value < 1f) { job.cancel(); scope.launch { fill.animateTo(0f, tween(200)) } }
                }
            },
        contentAlignment = Alignment.Center,
    ) { Gothic(if (fill.value > 0f) "Encendiendo" else "Mantén para encender", 27) }
}

@Composable
private fun LinkHelp(act: Actions) {
    Say("Pon una canción y entra a Configuración, Calidad del audio, Ecualizador. Spotify te traerá de vuelta con el enlace hecho.", Nx.Ash, 15, Modifier.padding(horizontal = 6.dp))
}

// ── Taller ──────────────────────────────────────────────────────────────────

@UnstableApi
@Composable
private fun TallerTab(vm: EqViewModel, out: Outside, act: Actions, go: (Tab) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.padding(start = 6.dp, top = 8.dp)) { Gothic("Taller", 34); Say("Ajustes finos. No hace falta entrar para escuchar.", Nx.Ash, 15) }
        for ((t, d) in listOf(Tab.PARLANTES to "Protección de graves y calibración", Tab.FORJA to "Tono, potencia y DAC Hi-Res", Tab.ORGANO to "Ecualizador de 10 bandas")) {
            Row(Modifier.fillMaxWidth().ironPlate().clickable(role = Role.Button) { go(t) }.padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(34.dp)) { sigil(t, Nx.BrassHi, false) }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) { Gothic(t.label, 25); Say(d, Nx.Ash, 15) }
            }
        }
        if (out.links > 0) CheckPlate(vm, out, act)
        if (!out.hasNotifAccess) TrackPlate(out, act)
        Plate("Tus archivos", note = "FLAC, WAV o MP3 pasan por el DAC Hi-Res de la Forja.") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ForgeButton("Abrir música", act.openAudio, Modifier.weight(1f))
                ForgeButton("Cargar AutoEq", act.openAutoEq, Modifier.weight(1f))
            }
            vm.message?.let { Say(it, Nx.Candle, 14, Modifier.padding(top = 10.dp)) }
            if (out.format != "—") Say("Cadena: ${out.format}", Nx.Ash, 14, Modifier.padding(top = 10.dp))
        }
        ForgeButton("Si se corta solo: quitar límite de batería", act.battery, Modifier.fillMaxWidth())
        Say("NEXUS.EQ ${BuildConfig.VERSION_NAME}${if (BuildConfig.NOW_PLAYING) "" else " lite"} · ${out.event}", Nx.Ash, 13, Modifier.padding(horizontal = 6.dp))
    }
}

@UnstableApi
@Composable
private fun CheckPlate(vm: EqViewModel, out: Outside, act: Actions) {
    val c = vm.check
    Plate("¿No notas cambios?", note = "Con música sonando, alterna tres veces entre tu sonido y uno de radio a pilas, y mide la salida del teléfono.") {
        if (c.running) Say(if (c.radio) "Ahora: RADIO A PILAS" else "Ahora: TU SONIDO", if (c.radio) Nx.Candle else Nx.GlassGreen, 20, bold = true, modifier = Modifier.padding(vertical = 12.dp))
        else {
            c.result?.let {
                val device = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}, Android ${android.os.Build.VERSION.RELEASE}"
                Say(
                    when (it.verdict) {
                        EngineCheck.Verdict.WORKS -> "Funciona: los graves bajaron ${it.dropDb.roundToInt()} dB en modo radio. Si tus presets te parecen suaves, sube la Fuerza en el Puente."
                        EngineCheck.Verdict.IGNORED -> "El teléfono acepta el ecualizador, pero no lo aplica al sonido. Envía una captura de esto."
                        EngineCheck.Verdict.UNKNOWN -> "No pude medir. Repite con una canción con bajo y buen volumen. Si oíste el cambio a radio, funciona."
                    }, if (it.verdict == EngineCheck.Verdict.WORKS) Nx.GlassGreen else Nx.Candle, 16, bold = true,
                )
                Say(device, Nx.Ash, 14, Modifier.padding(top = 4.dp, bottom = 12.dp))
            }
            ForgeButton(if (out.hasSpectrum) "Probar el ecualizador" else "Permitir medir el sonido", if (out.hasSpectrum) vm::runCheck else act.wakeSpectrum, Modifier.fillMaxWidth(), Face.BRASS)
        }
    }
}

/** Mantener presionado: suena el original al mismo volumen percibido. */
@Composable
private fun CompareBar(vm: EqViewModel) {
    val haptic = LocalHapticFeedback.current
    val on = vm.comparing
    Box(
        Modifier.fillMaxWidth().height(52.dp)
            .background(if (on) Nx.WaxFace else Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.35f), Color.Black.copy(alpha = 0.15f))))
            .semantics { role = Role.Button; contentDescription = "Comparar con el original"; onClick("alternar") { vm.compare(!vm.comparing); true } }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(); vm.compare(true); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    try { waitForUpOrCancellation() } finally { vm.compare(false) }
                }
            },
        contentAlignment = Alignment.Center,
    ) { Say(if (on) "Suena el original, al mismo volumen" else "Mantén presionado para oír el original", if (on) Color.White else Nx.Bone, 15, bold = true) }
}

@Composable
private fun TrackPlate(out: Outside, act: Actions) {
    val st = out.track; val tr = out.transport
    if (st == null || tr == null) {
        if (!out.hasNotifAccess) Plate("Ver y controlar la canción", note = "Necesita el acceso a notificaciones. El ecualizador funciona igual sin él.") { ForgeButton("Dar acceso", act.notifAccess, Modifier.fillMaxWidth()) }
        return
    }
    Plate(null) {
        Say(st.title, size = 20, bold = true, lines = 1)
        Say(listOf(st.artist, st.source).filter { it.isNotBlank() }.joinToString(" · "), Nx.Ash, 15, lines = 1)
        Spacer(Modifier.height(8.dp))
        var drag by remember { mutableStateOf<Float?>(null) }
        val dur = st.durationMs.coerceAtLeast(1L).toFloat()
        val pos = (drag ?: st.positionMs.toFloat()).coerceIn(0f, dur)
        GearSlider(formatTime(pos.toLong()), if (st.durationMs > 0) formatTime(st.durationMs) else "--:--", pos, 0f..dur, { drag = it }, onDone = { drag?.let { tr.onSeek(it.toLong()) }; drag = null })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ForgeButton("Anterior", tr.onPrev, Modifier.weight(1f))
            ForgeButton(if (st.playing) "Pausa" else "Tocar", tr.onPlayPause, Modifier.weight(1.2f), Face.BRASS)
            ForgeButton("Siguiente", tr.onNext, Modifier.weight(1f))
        }
    }
}

// ── Presets ─────────────────────────────────────────────────────────────────

private val etchFreqs = EqMath.logGrid(48, 30.0, 16000.0)
private const val MINE = "Míos"
private const val QUICK = "Rápidos"
private val QUICK_IDS = listOf("thrash", "metal", "death_metal", "rock", "en_vivo", "bass_boost", "voces", "plano")

@Composable
private fun SonidosTab(vm: EqViewModel, onDone: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    var cat by rememberSaveable { mutableStateOf(QUICK) }
    var saving by remember { mutableStateOf(false) }
    val list = if (cat == MINE) vm.customPresets else if (cat == QUICK) QUICK_IDS.mapNotNull(Presets::byId) else listOfNotNull(Presets.byId("plano")) + Presets.all.filter { it.category == cat }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Gothic("Sonidos", 34, Modifier.weight(1f))
            ForgeButton("Guardar el mío", { saving = true })
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (c in listOf(QUICK) + Presets.categories.filter { it != Presets.BASE } + MINE) {
                val on = c == cat
                Box(
                    Modifier.height(48.dp).clip(Nx.CutSm).background(if (on) Nx.WaxFace else Brush.verticalGradient(listOf(Nx.IronHi, Nx.IronLo)))
                        .border(1.dp, if (on) Nx.BloodHi else Nx.BrassLo, Nx.CutSm).selectable(on, role = Role.Tab) { cat = c }.padding(horizontal = 15.dp),
                    contentAlignment = Alignment.Center,
                ) { Say(c, if (on) Color.White else Nx.Bone, 15, bold = on, lines = 1) }
            }
        }
        if (list.isEmpty()) Say("Todavía no guardas ninguno. Ajusta la Forja o el Órgano y toca «Guardar el mío».", Nx.Ash, 16, Modifier.padding(24.dp))
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(list, key = { it.id }) { p ->
                PresetRow(p, p.id == vm.s.presetId, if (cat == MINE) ({ vm.deleteCustom(p.id) }) else null) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress); vm.selectPreset(p)
                }
            }
        }
        ForgeButton("Listo: ${vm.s.presetName}", onDone, Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), Face.BRASS)
    }
    if (saving) SaveDialog(vm, { saving = false }) { saving = false; cat = MINE }
}

@Composable
private fun PresetRow(p: Preset, on: Boolean, onDelete: (() -> Unit)?, onPick: () -> Unit) {
    val resp = remember(p) { EqMath.responseDb(p.filters, EqMath.DEFAULT_FS, etchFreqs) }
    Row(
        Modifier.fillMaxWidth().clip(Nx.Cut).background(if (on) Brush.horizontalGradient(listOf(Color(0xFF4A1118), Nx.Iron)) else Brush.verticalGradient(listOf(Nx.IronHi, Nx.IronLo)))
            .background(Nx.Grain).border(if (on) 1.5.dp else 1.dp, if (on) Nx.BrassEdge else Brush.linearGradient(listOf(Nx.BrassLo, Nx.IronHi)), Nx.Cut)
            .selectable(on, role = Role.RadioButton, onClick = onPick).padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Say(p.name, if (on) Nx.BrassHi else Nx.Bone, 18, bold = true)
            Say(p.description, Nx.Ash, 14)
            if (p.origin.isNotEmpty() && p.filters.isNotEmpty()) Say("Rehecho desde ${p.origin.replace(" · ", ", ")}", Nx.Brass, 13)
        }
        Spacer(Modifier.width(12.dp))
        Column(horizontalAlignment = Alignment.End) {
            CurveEtch(resp, on, Modifier.width(84.dp).height(42.dp))
            if (onDelete != null) TextButton(onClick = onDelete) { Text("Borrar", color = Nx.BloodHi) }
        }
    }
}

@Composable
private fun SaveDialog(vm: EqViewModel, onClose: () -> Unit, onSaved: () -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onClose, containerColor = Nx.Iron, shape = Nx.Cut,
        title = { Gothic("Guardar preset", 26) },
        text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Nombre") }) },
        confirmButton = { TextButton(onClick = { if (vm.saveCurrentAsPreset(name)) onSaved() }) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancelar") } },
    )
}

// ── Forja ───────────────────────────────────────────────────────────────────

@Composable
private fun ForjaTab(vm: EqViewModel, out: Outside) {
    val s = vm.s
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Gothic("Forja", 34, Modifier.padding(start = 6.dp, top = 8.dp))
        Plate("Tono") {
            GearSlider("Graves", "${fmt(s.bass)} dB", s.bass.toFloat(), -12f..12f, { vm.setBass(it.toDouble()) }, hint = "bombo y bajo", origin = 0f)
            GearSlider("Medios", "${fmt(s.mid)} dB", s.mid.toFloat(), -12f..12f, { vm.setMid(it.toDouble()) }, hint = "voz y guitarra", origin = 0f)
            GearSlider("Agudos", "${fmt(s.treble)} dB", s.treble.toFloat(), -12f..12f, { vm.setTreble(it.toDouble()) }, hint = "platillos y aire", origin = 0f)
        }
        Plate("Potencia") {
            GearSlider("Fuerza", "${s.strength} %", s.strength.toFloat(), 50f..200f, { vm.setStrength(it.roundToInt()) }, hint = "del preset", origin = 100f)
            GearSlider("Amplificador", "${fmt(s.amp)} dB", s.amp.toFloat(), 0f..12f, { vm.setAmp(it.toDouble()) }, hint = "sobre el volumen del teléfono")
            Say(if (vm.totalDb() > 0) "Sobre 0 dB actúa el limitador: suena más fuerte y pierde pegada." else "Margen contra saturación: ${fmt(vm.totalDb())} dB.", if (vm.totalDb() > 0) Nx.Candle else Nx.Ash, 14)
            Spacer(Modifier.height(14.dp))
            Say("Dinámica", bold = true, size = 16, modifier = Modifier.padding(bottom = 8.dp))
            Levers(Dynamics.entries.map { it to it.label }, s.dynamics, vm::setDynamics)
            Say(s.dynamics.hint, Nx.Ash, 14, Modifier.padding(top = 6.dp))
        }
        Plate("Sentidos") {
            SealToggle(
                "Sonoridad adaptativa",
                if (s.adaptive && out.attenuationDb > 7) "Volumen ${fmt(-out.attenuationDb)} dB: repone los graves que el oído pierde" else "Al bajar el volumen, repone los graves que el oído pierde",
                s.adaptive, vm::setAdaptive,
            )
            Spacer(Modifier.height(10.dp))
            GearSlider("Estéreo", "${s.space} %", s.space.toFloat(), 0f..100f, { vm.setSpace(it.roundToInt()) }, hint = "depende del teléfono")
            GearSlider("Refuerzo grave", "${s.bassBoost} %", s.bassBoost.toFloat(), 0f..100f, { vm.setBassBoost(it.roundToInt()) }, hint = "depende del teléfono")
        }
        Plate("DAC Hi-Res", note = "Solo para tus archivos. Spotify no entrega su audio a otras apps.") {
            val d = s.dac
            Say("Sobremuestreo", bold = true, size = 16, modifier = Modifier.padding(bottom = 8.dp))
            Levers(listOf(1 to "Nativo", 2 to "2×", 4 to "4×"), d.oversample) { vm.setDac(d.copy(oversample = it)) }
            Spacer(Modifier.height(14.dp))
            Say("Filtro de reconstrucción", bold = true, size = 16, modifier = Modifier.padding(bottom = 8.dp))
            Levers(DacFilter.entries.map { it to it.label }, d.filter) { vm.setDac(d.copy(filter = it)) }
            Say(d.filter.hint, Nx.Ash, 14, Modifier.padding(top = 6.dp, bottom = 12.dp))
            DacSlider("Válvula", "armónicos cálidos", d.tube, 1.0) { vm.setDac(d.copy(tube = it)) }
            DacSlider("Escena de sala", "para audífonos", d.crossfeed, 1.0) { vm.setDac(d.copy(crossfeed = it)) }
            DacSlider("Ancho", "100 % = original", d.width, 2.0, 1.0) { vm.setDac(d.copy(width = it)) }
            if (out.format != "—") Say("Cadena: ${out.format}", Nx.GlassGreen, 14, Modifier.padding(top = 4.dp))
        }
    }
}

/** Aplica al soltar: cambiar el DAC reabre la salida de audio. */
@Composable
private fun DacSlider(label: String, hint: String, value: Double, max: Double, origin: Double = 0.0, onSet: (Double) -> Unit) {
    var live by remember(value) { mutableStateOf(value.toFloat()) }
    GearSlider(label, "${(live * 100).roundToInt()} %", live, 0f..max.toFloat(), { live = (it * 20).roundToInt() / 20f }, hint = hint, origin = origin.toFloat(), onDone = { onSet(live.toDouble()) })
}

// ── Parlantes ───────────────────────────────────────────────────────────────

@UnstableApi
@Composable
private fun ParlantesTab(vm: EqViewModel, out: Outside, act: Actions) {
    val sp = vm.speaker
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Gothic("Parlantes", 34, Modifier.padding(start = 6.dp, top = 8.dp))
        Column(Modifier.fillMaxWidth().ironPlate().padding(horizontal = 18.dp, vertical = 16.dp)) {
            Say("Conectado ahora", Nx.GlassGreen, 14, bold = true)
            Say(sp.name, size = 24, bold = true, lines = 1)
            Say(if (vm.fresh == sp.name) "Es nuevo: partí con ${vm.s.presetName}. Cámbialo y quedará guardado." else "Preset ${vm.s.presetName}. Lo que ajustes queda guardado para este.", Nx.Ash, 15)
            Spacer(Modifier.height(12.dp))
            SealToggle("Protección de graves", if (sp.guard) "Corta lo que este parlante no alcanza a reproducir" else "Apagada: pasa todo el grave", sp.guard, vm::setGuard)
            if (sp.guard) GearSlider("Grave más bajo", "${sp.floorHz.roundToInt()} Hz", sp.floorHz.toFloat(), SpeakerBook.FLOOR_MIN.toFloat()..SpeakerBook.FLOOR_MAX.toFloat(), { vm.setFloor(it.toDouble()) }, hint = "súbelo si distorsiona")
        }
        CalibPlate(vm, out, act)
        val others = vm.speakers.filter { it.id != sp.id }
        Plate("Guardados", note = if (others.isEmpty()) "Conecta otro parlante por Bluetooth y aparecerá aquí con su propio sonido." else "Al conectarlos cargan su sonido solos.") {
            for (o in others) Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Say(o.name, size = 17, bold = true, lines = 1)
                    Say(listOfNotNull(o.settings.presetName, if (o.guard) "desde ${o.floorHz.roundToInt()} Hz" else null, if (o.calibration.isNotEmpty()) "calibrado" else null).joinToString(" · "), Nx.Ash, 14, lines = 1)
                }
                TextButton(onClick = { vm.forgetSpeaker(o.id) }) { Text("Olvidar", color = Nx.BloodHi) }
            }
        }
    }
}

@UnstableApi
@Composable
private fun CalibPlate(vm: EqViewModel, out: Outside, act: Actions) {
    val c = vm.calib; val sp = vm.speaker
    Plate("Calibrar", note = "Afina medios y agudos con el micrófono del celular. No graba archivos y no toca los graves.") {
        if (sp.kind == RouteKind.PHONE || sp.kind == RouteKind.WIRED) { Say("Conecta un parlante Bluetooth para calibrarlo. No sirve con audífonos.", size = 16); return@Plate }
        if (sp.calibration.isNotEmpty()) {
            SealToggle("Corrección medida", "${sp.calibration.size} ajustes. Apágala para comparar", sp.calibrated, vm::useCalibration)
            CurveEtch(remember(sp.calibration) { EqMath.responseDb(sp.calibration, EqMath.DEFAULT_FS, etchFreqs) }, sp.calibrated, Modifier.fillMaxWidth().height(64.dp).padding(vertical = 6.dp))
        }
        if (c.busy) {
            Say("Midiendo posición ${c.takes.size + 1} de ${EqViewModel.TAKES}. Silencio y quieto, son 9 segundos.", Nx.Candle, 16, bold = true)
            Spacer(Modifier.height(10.dp)); ForgeButton("Cancelar", vm::cancelMeasure, Modifier.fillMaxWidth())
        } else {
            val step = if (c.done) 0 else c.takes.size
            if (!c.done) Say(
                when (step) {
                    0 -> "Pon el parlante a volumen medio y el celular a unos 50 cm, con el micrófono apuntando a él. Sonará un barrido de grave a agudo."
                    1 -> "Primera lista. Mueve el celular unos 20 cm a la izquierda, a la misma distancia."
                    else -> "Falta una. Ahora unos 20 cm a la derecha del punto inicial."
                }, size = 16,
            )
            c.message?.let { Say(it, Nx.Candle, 15, Modifier.padding(top = 8.dp), bold = true) }
            Spacer(Modifier.height(12.dp))
            ForgeButton(
                if (!out.hasSpectrum) "Permitir el micrófono" else if (step > 0) "Medir posición ${step + 1} de ${EqViewModel.TAKES}" else if (sp.calibration.isNotEmpty()) "Calibrar de nuevo" else "Empezar",
                if (!out.hasSpectrum) act.wakeSpectrum else vm::measure, Modifier.fillMaxWidth(), Face.BRASS,
            )
            if (step > 0) { Spacer(Modifier.height(8.dp)); ForgeButton("Empezar de cero", vm::cancelMeasure, Modifier.fillMaxWidth()) }
        }
    }
}

// ── Órgano ──────────────────────────────────────────────────────────────────

@Composable
private fun OrganoTab(vm: EqViewModel) {
    val haptic = LocalHapticFeedback.current
    val chain: List<FilterSpec> = remember(vm.s) { vm.s.chain() }
    val resp = remember(chain) { EqMath.responseDb(chain, EqMath.DEFAULT_FS, EqMath.logGrid(120, 31.0, 16000.0)) }
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 6.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Gothic("Órgano", 34)
                Say("Arrastra cada tubo. Se suma a ${vm.s.presetName}.", Nx.Ash, 14, lines = 1)
            }
            ForgeButton("Volver a cero", vm::resetBands)
        }
        Spacer(Modifier.height(10.dp))
        Column(Modifier.fillMaxWidth().weight(1f).ironPlate().padding(horizontal = 10.dp, vertical = 16.dp)) {
            CurveEtch(resp, true, Modifier.fillMaxWidth().height(84.dp).padding(horizontal = 8.dp))
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().weight(1f)) {
                EqMath.TEN_BANDS.forEachIndexed { i, f ->
                    val v = vm.s.bands[i]
                    val name = if (f >= 1000) "${(f / 1000).toInt()}k" else "${f.toInt()}"
                    Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Carved(if (v == 0.0) "0" else fmt(v), if (v == 0.0) Nx.Ash else Nx.Candle, 12)
                        OrganPipe(name, v, { n -> if (n != v) { if (n == 0.0) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); vm.setBand(i, n) } }, Modifier.weight(1f).fillMaxWidth())
                        Carved(name, Nx.Bone, 13, Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

/** Tubo de órgano como fader: la altura es la ganancia (±12 dB). */
@Composable
private fun OrganPipe(name: String, value: Double, onChange: (Double) -> Unit, modifier: Modifier) {
    val change by rememberUpdatedState(onChange)
    Canvas(
        modifier.semantics {
            contentDescription = "Banda $name hercios"; stateDescription = "${fmt(value)} decibeles"
            progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), -12f..12f, 47)
            setProgress { change(snapTone(it.toDouble())); true }
        }.pointerInput(Unit) {
            fun at(y: Float): Double { val u = ((y - size.height * 0.05f) / (size.height * 0.62f)).coerceIn(0f, 1f); return snapTone(12.0 - u * 24.0) }
            awaitEachGesture {
                val d = awaitFirstDown(); d.consume(); change(at(d.position.y))
                while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == d.id } ?: break; if (!c.pressed) break; c.consume(); change(at(c.position.y)) }
            }
        },
    ) {
        val w = size.width; val h = size.height
        fun y(v: Double) = (h * (0.05 + (12 - v) / 24 * 0.62)).toFloat()
        val pw = w * 0.72f; val x = (w - pw) / 2; val top = y(value); val mouth = h * 0.80f
        drawLine(Nx.Brass.copy(alpha = 0.55f), Offset(0f, y(0.0)), Offset(w, y(0.0)), 1.dp.toPx())
        drawRect(Color.Black.copy(alpha = 0.35f), Offset(x, h * 0.05f), Size(pw, h * 0.92f))
        val body = Path().apply {
            moveTo(x, top + pw * 0.3f); quadraticTo(w / 2, top - pw * 0.3f, x + pw, top + pw * 0.3f)
            lineTo(x + pw, mouth); lineTo(w / 2 + pw * 0.14f, h); lineTo(w / 2 - pw * 0.14f, h); lineTo(x, mouth); close()
        }
        drawPath(body, Brush.horizontalGradient(listOf(Color(0xFF35281A), Nx.Brass, Color(0xFFF3DDA2), Nx.Brass, Color(0xFF241A0F)), x, x + pw))
        drawPath(body, Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)), top, h))
        val e = (abs(value) / 12).toFloat()
        val glow = if (value > 0) Nx.Ember else if (value < 0) Nx.GlassBlue else Nx.BrassLo
        val c = Offset(w / 2, mouth - pw * 0.35f)
        if (e > 0) drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = 0.35f + 0.5f * e), Color.Transparent), c, pw * (0.8f + e)), pw * (0.8f + e), c)
        drawPath(archPath(Rect(c.x - pw * 0.26f, c.y - pw * 0.55f, c.x + pw * 0.26f, c.y + pw * 0.4f)), if (e > 0) glow else Color(0xFF0C0806))
        // Anillo de agarre.
        drawRect(Nx.BrassFace, Offset(x - 2.dp.toPx(), top + pw * 0.42f), Size(pw + 4.dp.toPx(), 6.dp.toPx()))
    }
}
