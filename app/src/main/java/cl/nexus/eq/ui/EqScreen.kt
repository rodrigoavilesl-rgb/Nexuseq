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
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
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
    PUENTE("Puente"), SONIDOS("Sonidos"), FORJA("Amplificador"), ORGANO("Ecualizador"), PARLANTES("Parlantes"), TALLER("Taller");
    /** Lo avanzado vive dentro del Taller. */
    val inWorkshop get() = this == FORJA || this == ORGANO || this == PARLANTES
}

@UnstableApi
@Composable
fun EqScreen(vm: EqViewModel, out: Outside, levels: () -> FloatArray, act: Actions, animate: Boolean = true, showGates: Boolean = true, gateAt: Float = -1f, startTab: Int = 0) {
    var tab by rememberSaveable { mutableIntStateOf(startTab) }
    fun go(t: Tab) { tab = t.ordinal }
    val now = Tab.entries[tab]
    // Las compuertas son parte del ritual: solo aparecen si el equipo está apagado.
    val gates = remember { Animatable(if (gateAt >= 0f) gateAt else if (showGates && animate && vm.stage == 0) 0f else 1f) }
    LaunchedEffect(Unit) { if (gateAt < 0f && gates.value < 1f) { delay(500); gates.animateTo(1f, tween(1000, easing = FastOutSlowInEasing)) } }
    BackHandler(now != Tab.PUENTE) { go(if (now.inWorkshop) Tab.TALLER else Tab.PUENTE) }
    Box(Modifier.fillMaxSize().hull()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            if (now.inWorkshop) TextButton(onClick = { go(Tab.TALLER) }, Modifier.padding(start = 6.dp)) { Say("‹ Taller", Nx.Glow, 16, bold = true) }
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
        if (gates.value < 1f) BlastDoors({ gates.value }, Modifier.fillMaxSize().pointerInput(Unit) { awaitEachGesture { awaitFirstDown() } })
    }
}

@Composable
private fun TabRail(sel: Tab, onSelect: (Tab) -> Unit) {
    Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Nx.HullHi, Nx.HullLo))).background(Nx.Brushed)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Nx.SteelEdge))
        Row(Modifier.fillMaxWidth().navigationBarsPadding()) {
            for (t in listOf(Tab.PUENTE, Tab.SONIDOS, Tab.TALLER)) {
                val on = t == sel
                Column(
                    Modifier.weight(1f).selectable(on, role = Role.Tab) { onSelect(t) }.padding(top = 8.dp, bottom = 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Canvas(Modifier.size(30.dp)) { sigil(t, if (on) Nx.Glow else Nx.Dim, on) }
                    Say(t.label, if (on) Nx.Glow else Nx.Dim, 15, bold = on, lines = 1)
                }
            }
        }
    }
}

private fun DrawScope.sigil(t: Tab, c: Color, on: Boolean) {
    val w = size.width; val st = Stroke(2.dp.toPx())
    if (on) drawCircle(Brush.radialGradient(listOf(Nx.Glow.copy(alpha = 0.35f), Color.Transparent), center, w * 0.75f), w * 0.75f)
    when (t) {
        Tab.PUENTE -> { drawRect(c, Offset(w * .06f, w * .22f), Size(w * .88f, w * .56f), style = st); drawArc(c, 200f, 140f, false, Offset(w * .16f, w * .36f), Size(w * .34f, w * .34f), style = st); drawLine(c, Offset(w * .33f, w * .62f), Offset(w * .44f, w * .40f), st.width); drawCircle(c, w * .11f, Offset(w * .73f, w * .50f), style = st) }
        Tab.SONIDOS -> for ((i, h) in listOf(.34f, .62f, .84f, .50f, .70f).withIndex()) { val x = w * (.14f + i * .18f); drawLine(c, Offset(x, w * .92f), Offset(x, w * (.92f - h)), 3.4.dp.toPx()) }
        Tab.TALLER -> { drawCircle(c, w * .36f, center, style = st); drawCircle(c, w * .14f, center, style = st); for (k in 0..5) rotate(60f * k, center) { drawLine(c, Offset(w / 2, w * .02f), Offset(w / 2, w * .14f), 3.4.dp.toPx()) } }
        Tab.FORJA -> { drawCircle(c, w * .34f, Offset(w / 2, w * .54f), style = st); drawLine(c, Offset(w / 2, w * .54f), Offset(w * .70f, w * .32f), st.width); for (k in -3..3) rotate(40f * k, Offset(w / 2, w * .54f)) { drawLine(c, Offset(w / 2, w * .06f), Offset(w / 2, w * .13f), st.width) } }
        Tab.PARLANTES -> { drawRect(c, Offset(w * .22f, w * .06f), Size(w * .56f, w * .88f), style = st); drawCircle(c, w * .17f, Offset(w / 2, w * .64f), style = st); drawCircle(c, w * .07f, Offset(w / 2, w * .28f), style = st) }
        Tab.ORGANO -> for ((i, y) in listOf(.34f, .58f, .24f, .66f).withIndex()) { val x = w * (.17f + i * .22f); drawLine(c, Offset(x, w * .08f), Offset(x, w * .92f), st.width); drawRect(c, Offset(x - w * .08f, w * y), Size(w * .16f, w * .12f)) }
    }
}

// ── Puente ──────────────────────────────────────────────────────────────────

private val shapeFreqs = EqMath.logGrid(SPECTRUM_BANDS, 45.0, 15000.0)

/** Frente del receptor: display, agujas, núcleo, cuatro sistemas en orden y un solo botón con el paso siguiente. */
@UnstableApi
@Composable
private fun PuenteTab(vm: EqViewModel, out: Outside, levels: () -> FloatArray, act: Actions, animate: Boolean, goSounds: () -> Unit, goSpeaker: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val chain = remember(vm.s) { vm.s.chain() }
    val shape = remember(chain) { EqMath.responseDb(chain, EqMath.DEFAULT_FS, shapeFreqs).let { r -> FloatArray(r.size) { ((r[it] + 12) / 24).coerceIn(0.0, 1.0).toFloat() } } }
    val linked = out.links > 0 || (out.track?.source == "Archivo local" && out.track.playing)
    val on = vm.stage == SoundRepo.FULL
    val light by animateFloatAsState(vm.stage / 4f, tween(if (animate) 600 else 0), label = "luz")
    val st = rememberReceiver(levels, { light }, animate)
    val force = FORCES.minBy { abs(it.first - vm.s.strength) }
    LaunchedEffect(vm.stage) { if (vm.igniting) haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 6.dp)) {
        // Mueble: costados de nogal y frente de aluminio.
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(Nx.CutSm).background(Nx.Void)) {
            Cheek(left = true)
            Column(Modifier.weight(1f).background(Nx.AluFace).background(Nx.Brushed)) {
                Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp).height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                    Title("NEXUS", 19, color = Nx.Ink)
                    Say("Receptor estelar", Nx.InkDim, 14, Modifier.padding(start = 10.dp).weight(1f), lines = 1)
                    if (on && !vm.igniting) SmallKey("Apagar", vm::shutDown)
                }
                Canvas(Modifier.fillMaxWidth().height(6.dp)) { hazard(0f, size.height, 0f, size.width * 0.16f); drawRect(Color(0x33000000), Offset(size.width * 0.17f, size.height * .42f), Size(size.width, 1.dp.toPx())) }
                Display(vm, out, st, shape, { light }, linked, force.second, act)
                Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(104.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Meter("Graves", Modifier.weight(1f)) { NeedleMeter(st, false, { light }, it) }
                    EnergyCore(st, { light }, Modifier.width(80.dp).fillMaxHeight())
                    Meter("Agudos", Modifier.weight(1f)) { NeedleMeter(st, true, { light }, it) }
                }
                Spacer(Modifier.height(8.dp))
                Station(1, "Enlace", if (out.links > 0) "Spotify" else if (linked) "Tu archivo" else "Esperando", linked && vm.stage >= 1, !linked, null)
                Station(2, "Parlante", vm.speaker.name, vm.stage >= 2, false, goSpeaker)
                Station(3, "Sonido", vm.s.presetName, vm.stage >= 3, false, goSounds)
                Station(4, "Fuerza", null, vm.stage >= 4, false, null) {
                    KeyRow(FORCES, force.first) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); vm.setStrength(it) }
                }
                Box(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 12.dp)) {
                    when {
                        vm.igniting || (linked && !on) -> PowerKey(vm.igniting, vm.stage, vm::ignite, vm::charge)
                        on && linked -> Box(Modifier.clip(Nx.CutSm).border(1.dp, Color(0xFF565F64), Nx.CutSm)) { CompareBar(vm) }
                        else -> KeyButton(if (on) "Encendido. Pon música en Spotify" else "Paso 1: abrir Spotify", act.openSpotify, Modifier.fillMaxWidth().height(60.dp), Face.LIT)
                    }
                }
            }
            Cheek(left = false)
        }
        if (!linked) LinkHelp(act)
        if (out.track != null) { Spacer(Modifier.height(10.dp)); TrackPlate(out, act) }
    }
}

private val FORCES = listOf(70 to "Suave", 100 to "Normal", 150 to "Brutal")
private val CALLS = listOf("ENLACE ESTABLE", "PARLANTE EN LÍNEA", "SONIDO CARGADO", "FUERZA TOTAL")

/** Costado de nogal con refuerzo blindado. */
@Composable
private fun Cheek(left: Boolean) = Canvas(Modifier.width(13.dp).fillMaxHeight()) {
    drawRect(Nx.Walnut)
    drawRect(Brush.horizontalGradient(if (left) listOf(Color(0x66FFFFFF), Color.Transparent, Color(0x99000000)) else listOf(Color(0x99000000), Color.Transparent, Color(0x40FFFFFF))))
    for (y in listOf(0f, size.height - 30.dp.toPx())) { drawRect(Brush.verticalGradient(listOf(Color(0xFF5B656B), Color(0xFF262B2F)), y, y + 30.dp.toPx()), Offset(0f, y), Size(size.width, 30.dp.toPx())); hexBolt(Offset(size.width / 2, y + 15.dp.toPx()), 4.dp.toPx()) }
}

@Composable
private fun SmallKey(text: String, onClick: () -> Unit) = Box(
    Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center,
) {
    Box(Modifier.clip(Nx.CutSm).background(Brush.verticalGradient(listOf(Color(0xFF3B4348), Color(0xFF1D2124)))).border(1.dp, Color(0xFF6B757A), Nx.CutSm).padding(horizontal = 10.dp, vertical = 6.dp)) { Say(text, Nx.Text, 14, bold = true, lines = 1) }
}

@Composable
private fun Meter(label: String, modifier: Modifier, face: @Composable (Modifier) -> Unit) = Column(modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
    face(Modifier.fillMaxWidth().weight(1f)); Say(label, Nx.Ink, 13, Modifier.padding(top = 1.dp), bold = true, lines = 1)
}

/** Display fluorescente: avisos arriba, analizador al centro y texto de matriz abajo. */
@Composable
private fun Display(vm: EqViewModel, out: Outside, st: ReceiverState, shape: FloatArray, light: () -> Float, linked: Boolean, force: String, act: Actions) {
    val calibrated = vm.speaker.calibration.isNotEmpty() && vm.speaker.calibrated
    val text = when { vm.igniting -> CALLS[vm.stage.coerceIn(1, 4) - 1]; vm.stage == 0 -> "EN ESPERA"; vm.comparing -> "ORIGINAL"; else -> vm.s.presetName.uppercase() }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)
            .drawBehind { glassWindow(Rect(2.dp.toPx(), 2.dp.toPx(), size.width - 2.dp.toPx(), size.height - 2.dp.toPx()), light()) }
            .padding(horizontal = 12.dp, vertical = 9.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Legend("ENLACE", linked && vm.stage >= 1); Legend("PROTEGIDO", vm.speaker.guard && vm.stage >= 2); Legend("CALIBRADO", calibrated && vm.stage >= 2)
            Legend(if (out.engineBands > 0) "${out.engineBands} BANDAS" else "BANDAS", out.engineBands > 0 && vm.stage >= 3)
        }
        FluoroSpectrum(st, shape, light, Modifier.fillMaxWidth().height(100.dp).padding(top = 7.dp).semantics { contentDescription = "Espectro de la música" })
        Row(Modifier.fillMaxWidth().padding(top = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Matrix(text, 21, Modifier.weight(1f), if (vm.stage == 0) Nx.Glow.copy(alpha = 0.45f) else if (vm.igniting) Nx.Lamp else Nx.Glow)
            if (vm.stage == SoundRepo.FULL && !vm.igniting) Matrix(force.uppercase(), 15, Modifier.padding(start = 8.dp), Nx.Lamp)
        }
        if (!out.hasSpectrum && vm.stage == SoundRepo.FULL) TextButton(onClick = act.wakeSpectrum) { Say("Activar agujas y espectro", Nx.Lamp, 15, bold = true) }
    }
}

@Composable
private fun Legend(text: String, on: Boolean) = Say(text, if (on) Nx.Lamp else Nx.Lamp.copy(alpha = 0.22f), 12, bold = true, lines = 1)

/** Un sistema de la secuencia: palanca, luz, nombre serigrafiado y su visor. */
@Composable
private fun Station(num: Int, name: String, value: String?, lit: Boolean, waiting: Boolean, onTap: (() -> Unit)?, content: (@Composable () -> Unit)? = null) {
    val u by animateFloatAsState(if (lit) 1f else 0f, tween(140), label = name)
    Row(
        Modifier.fillMaxWidth().then(if (onTap != null) Modifier.clickable(role = Role.Button, onClick = onTap) else Modifier).padding(horizontal = 10.dp).height(if (content != null) 60.dp else 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.width(44.dp).fillMaxHeight().semantics { contentDescription = "Sistema $num"; stateDescription = if (lit) "encendido" else "apagado" }) {
            batSwitch(Offset(14.dp.toPx(), size.height / 2), 9.5.dp.toPx(), u)
            val led = Offset(36.dp.toPx(), size.height / 2); val c = if (waiting) Nx.Lamp else Nx.Glow
            if (u > 0 || waiting) drawCircle(Brush.radialGradient(listOf(c.copy(alpha = 0.8f * maxOf(u, if (waiting) 0.7f else 0f)), Color.Transparent), led, 11.dp.toPx()), 11.dp.toPx(), led)
            drawCircle(Color(0xFF4A4F50), 5.dp.toPx(), led); drawCircle(if (waiting) c else lerp(Color(0xFF12302F), c, u), 3.6.dp.toPx(), led)
        }
        Say(name, Nx.Ink, 15, Modifier.width(66.dp), bold = true, lines = 1)
        if (content != null) Box(Modifier.weight(1f)) { content() }
        if (value != null) Box(
            Modifier.weight(1f).height(34.dp).clip(Nx.CutSm).background(Nx.Glass).border(1.dp, Color(0xFF6D6A60), Nx.CutSm).padding(horizontal = 10.dp), contentAlignment = Alignment.CenterStart,
        ) { Say(value, if (lit) Nx.Glow else if (waiting) Nx.Lamp else Nx.Dim, 17, bold = true, lines = 1) }
        if (onTap != null) Box(Modifier.padding(start = 8.dp).clip(Nx.CutSm).background(Nx.SteelFace).border(1.dp, Color(0xFF6B757A), Nx.CutSm).padding(horizontal = 9.dp, vertical = 6.dp)) { Say("Cambiar", Nx.Ink, 14, bold = true, lines = 1) }
    }
}

/** Tecla de encendido bajo franjas de seguridad: se mantiene hasta cargar. Con lector de pantalla basta un toque. */
@Composable
private fun PowerKey(igniting: Boolean, stage: Int, onFire: () -> Unit, onCharge: (Boolean) -> Unit) {
    val fire by rememberUpdatedState(onFire); val charge by rememberUpdatedState(onCharge); val busy by rememberUpdatedState(igniting)
    val haptic = LocalHapticFeedback.current
    val fill = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(igniting) { if (!igniting) fill.snapTo(0f) }
    Box(
        Modifier.fillMaxWidth().height(66.dp).clip(Nx.CutSm).drawBehind {
            hazard(0f, size.height, unit = 11.dp.toPx())
            val m = 9.dp.toPx(); val r = Size(size.width - 2 * m, size.height - 2 * m)
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF343B40), Color(0xFF14181A))), Offset(m, m), r, CornerRadius(3.dp.toPx()))
            // Barra de carga por segmentos.
            val n = 20; val u = if (igniting) stage / 4f else fill.value; val sw = r.width / n
            for (i in 0 until n) if ((i + 0.5f) / n < u) drawRect((if (igniting) Nx.Glow else Nx.Lamp).copy(alpha = 0.55f), Offset(m + i * sw + 1.5.dp.toPx(), m + r.height - 7.dp.toPx()), Size(sw - 3.dp.toPx(), 4.dp.toPx()))
        }
            .semantics { role = Role.Button; contentDescription = "Encender"; onClick("encender") { fire(); true } }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    if (busy) { waitForUpOrCancellation(); return@awaitEachGesture }
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); charge(true)
                    var fired = false
                    val job = scope.launch { fill.snapTo(0f); fill.animateTo(1f, tween(900, easing = LinearEasing)); fired = true; haptic.performHapticFeedback(HapticFeedbackType.LongPress); fire() }
                    waitForUpOrCancellation()
                    if (!fired) { job.cancel(); charge(false); scope.launch { fill.animateTo(0f, tween(180)) } }
                }
            },
        contentAlignment = Alignment.Center,
    ) { Title(if (igniting) "Encendiendo" else "Mantén para encender", 15, color = if (igniting) Nx.Glow else Nx.Lamp) }
}

@Composable
private fun LinkHelp(act: Actions) {
    Say("Pon una canción y entra a Configuración, Calidad del audio, Ecualizador. Spotify te traerá de vuelta con el enlace hecho.", Nx.Dim, 15, Modifier.padding(horizontal = 6.dp))
}

// ── Taller ──────────────────────────────────────────────────────────────────

@UnstableApi
@Composable
private fun TallerTab(vm: EqViewModel, out: Outside, act: Actions, go: (Tab) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.padding(start = 6.dp, top = 8.dp)) { Title("Taller", 22); Say("Ajustes finos. No hace falta entrar para escuchar.", Nx.Dim, 15) }
        Plate(null) { BatToggle("Sonidos de encendido", "Relés, servos y reactor al activar cada sistema", vm.fxOn, vm::setFx) }
        for ((t, d) in listOf(Tab.PARLANTES to "Protección de graves y calibración", Tab.FORJA to "Tono, potencia y DAC Hi-Res", Tab.ORGANO to "10 bandas, una por una")) {
            Row(Modifier.fillMaxWidth().hullPlate().clickable(role = Role.Button) { go(t) }.padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(34.dp)) { sigil(t, Nx.SteelHi, false) }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) { Title(t.label, 17); Say(d, Nx.Dim, 15) }
            }
        }
        if (out.links > 0) CheckPlate(vm)
        if (!out.hasNotifAccess) TrackPlate(out, act)
        Plate("Tus archivos", note = "FLAC, WAV o MP3 pasan por el DAC Hi-Res del Amplificador.") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KeyButton("Abrir música", act.openAudio, Modifier.weight(1f))
                KeyButton("Cargar AutoEq", act.openAutoEq, Modifier.weight(1f))
            }
            vm.message?.let { Say(it, Nx.Glow, 14, Modifier.padding(top = 10.dp)) }
            if (out.format != "—") Say("Cadena: ${out.format}", Nx.Dim, 14, Modifier.padding(top = 10.dp))
        }
        KeyButton("Si se corta solo: quitar límite de batería", act.battery, Modifier.fillMaxWidth())
        Say("NEXUS.EQ ${BuildConfig.VERSION_NAME}${if (BuildConfig.NOW_PLAYING) "" else " lite"} · ${out.event}", Nx.Dim, 13, Modifier.padding(horizontal = 6.dp))
    }
}

@UnstableApi
@Composable
private fun CheckPlate(vm: EqViewModel) {
    val c = vm.check
    Plate("¿No notas cambios?", note = "Con música sonando, alterna tres veces entre tu sonido y uno de radio a pilas.") {
        if (c.running) Say(if (c.radio) "Ahora: radio a pilas" else "Ahora: tu sonido", if (c.radio) Nx.Glow else Nx.Glow, 20, bold = true, modifier = Modifier.padding(vertical = 12.dp))
        else {
            if (c.done) Say("Si oíste la diferencia, funciona. Si no, abre el Ecualizador desde Spotify, pausa y dale play.", size = 16, modifier = Modifier.padding(bottom = 12.dp))
            KeyButton("Probar el ecualizador", vm::runCheck, Modifier.fillMaxWidth(), Face.LIT)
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
            .background(if (on) Nx.GlowFace else Brush.verticalGradient(listOf(Color(0xFF3B4348), Color(0xFF181C1F))))
            .semantics { role = Role.Button; contentDescription = "Comparar con el original"; onClick("alternar") { vm.compare(!vm.comparing); true } }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(); vm.compare(true); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    try { waitForUpOrCancellation() } finally { vm.compare(false) }
                }
            },
        contentAlignment = Alignment.Center,
    ) { Say(if (on) "Suena el original, al mismo volumen" else "Mantén presionado para oír el original", if (on) Color.White else Nx.Text, 15, bold = true) }
}

@Composable
private fun TrackPlate(out: Outside, act: Actions) {
    val st = out.track; val tr = out.transport
    if (st == null || tr == null) {
        if (!out.hasNotifAccess) Plate("Ver y controlar la canción", note = "Necesita el acceso a notificaciones. El ecualizador funciona igual sin él.") { KeyButton("Dar acceso", act.notifAccess, Modifier.fillMaxWidth()) }
        return
    }
    Plate(null) {
        Say(st.title, size = 20, bold = true, lines = 1)
        Say(listOf(st.artist, st.source).filter { it.isNotBlank() }.joinToString(" · "), Nx.Dim, 15, lines = 1)
        Spacer(Modifier.height(8.dp))
        var drag by remember { mutableStateOf<Float?>(null) }
        val dur = st.durationMs.coerceAtLeast(1L).toFloat()
        val pos = (drag ?: st.positionMs.toFloat()).coerceIn(0f, dur)
        FaderSlider(formatTime(pos.toLong()), if (st.durationMs > 0) formatTime(st.durationMs) else "--:--", pos, 0f..dur, { drag = it }, onDone = { drag?.let { tr.onSeek(it.toLong()) }; drag = null })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KeyButton("Anterior", tr.onPrev, Modifier.weight(1f))
            KeyButton(if (st.playing) "Pausa" else "Tocar", tr.onPlayPause, Modifier.weight(1.2f), Face.LIT)
            KeyButton("Siguiente", tr.onNext, Modifier.weight(1f))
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
            Title("Sonidos", 22, Modifier.weight(1f))
            KeyButton("Guardar el mío", { saving = true })
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (c in listOf(QUICK) + Presets.categories.filter { it != Presets.BASE } + MINE) {
                val on = c == cat
                Box(
                    Modifier.height(48.dp).clip(Nx.CutSm).background(if (on) Nx.GlowFace else Brush.verticalGradient(listOf(Nx.HullHi, Nx.HullLo)))
                        .border(1.dp, if (on) Nx.Glow else Nx.SteelLo, Nx.CutSm).selectable(on, role = Role.Tab) { cat = c }.padding(horizontal = 15.dp),
                    contentAlignment = Alignment.Center,
                ) { Say(c, if (on) Color.White else Nx.Text, 15, bold = on, lines = 1) }
            }
        }
        if (list.isEmpty()) Say("Todavía no guardas ninguno. Ajusta el Amplificador o el Ecualizador y toca «Guardar el mío».", Nx.Dim, 16, Modifier.padding(24.dp))
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(list, key = { it.id }) { p ->
                PresetRow(p, p.id == vm.s.presetId, if (cat == MINE) ({ vm.deleteCustom(p.id) }) else null) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress); vm.selectPreset(p)
                }
            }
        }
        KeyButton("Listo: ${vm.s.presetName}", onDone, Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), Face.LIT)
    }
    if (saving) SaveDialog(vm, { saving = false }) { saving = false; cat = MINE }
}

@Composable
private fun PresetRow(p: Preset, on: Boolean, onDelete: (() -> Unit)?, onPick: () -> Unit) {
    val resp = remember(p) { EqMath.responseDb(p.filters, EqMath.DEFAULT_FS, etchFreqs) }
    Row(
        Modifier.fillMaxWidth().clip(Nx.Cut).background(if (on) Brush.horizontalGradient(listOf(Color(0xFF0F4448), Nx.Hull)) else Brush.verticalGradient(listOf(Nx.HullHi, Nx.HullLo)))
            .background(Nx.Brushed).border(if (on) 1.5.dp else 1.dp, if (on) Nx.SteelEdge else Brush.linearGradient(listOf(Nx.SteelLo, Nx.HullHi)), Nx.Cut)
            .selectable(on, role = Role.RadioButton, onClick = onPick).padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Say(p.name, if (on) Nx.Glow else Nx.Text, 18, bold = true)
            Say(p.description, Nx.Dim, 14)
            if (p.origin.isNotEmpty() && p.filters.isNotEmpty()) Say("Rehecho desde ${p.origin.replace(" · ", ", ")}", Nx.Steel, 13)
        }
        Spacer(Modifier.width(12.dp))
        Column(horizontalAlignment = Alignment.End) {
            CurveTrace(resp, on, Modifier.width(84.dp).height(42.dp))
            if (onDelete != null) TextButton(onClick = onDelete) { Text("Borrar", color = Nx.Alert) }
        }
    }
}

@Composable
private fun SaveDialog(vm: EqViewModel, onClose: () -> Unit, onSaved: () -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onClose, containerColor = Nx.Hull, shape = Nx.Cut,
        title = { Title("Guardar preset", 17) },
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
        Title("Amplificador", 22, Modifier.padding(start = 6.dp, top = 8.dp))
        Plate("Tono") {
            FaderSlider("Graves", "${fmt(s.bass)} dB", s.bass.toFloat(), -12f..12f, { vm.setBass(it.toDouble()) }, hint = "bombo y bajo", origin = 0f)
            FaderSlider("Medios", "${fmt(s.mid)} dB", s.mid.toFloat(), -12f..12f, { vm.setMid(it.toDouble()) }, hint = "voz y guitarra", origin = 0f)
            FaderSlider("Agudos", "${fmt(s.treble)} dB", s.treble.toFloat(), -12f..12f, { vm.setTreble(it.toDouble()) }, hint = "platillos y aire", origin = 0f)
        }
        Plate("Potencia") {
            FaderSlider("Fuerza", "${s.strength} %", s.strength.toFloat(), 50f..200f, { vm.setStrength(it.roundToInt()) }, hint = "del preset", origin = 100f)
            FaderSlider("Amplificador", "${fmt(s.amp)} dB", s.amp.toFloat(), 0f..12f, { vm.setAmp(it.toDouble()) }, hint = "sobre el volumen del teléfono")
            Say(if (vm.totalDb() > 0) "Sobre 0 dB actúa el limitador: suena más fuerte y pierde pegada." else "Margen contra saturación: ${fmt(vm.totalDb())} dB.", if (vm.totalDb() > 0) Nx.Glow else Nx.Dim, 14)
            Spacer(Modifier.height(14.dp))
            Say("Dinámica", bold = true, size = 16, modifier = Modifier.padding(bottom = 8.dp))
            KeyRow(Dynamics.entries.map { it to it.label }, s.dynamics, vm::setDynamics)
            Say(s.dynamics.hint, Nx.Dim, 14, Modifier.padding(top = 6.dp))
        }
        Plate("Sentidos") {
            BatToggle(
                "Sonoridad adaptativa",
                if (s.adaptive && out.attenuationDb > 7) "Volumen ${fmt(-out.attenuationDb)} dB: repone los graves que el oído pierde" else "Al bajar el volumen, repone los graves que el oído pierde",
                s.adaptive, vm::setAdaptive,
            )
            Spacer(Modifier.height(10.dp))
            FaderSlider("Estéreo", "${s.space} %", s.space.toFloat(), 0f..100f, { vm.setSpace(it.roundToInt()) }, hint = "depende del teléfono")
            FaderSlider("Refuerzo grave", "${s.bassBoost} %", s.bassBoost.toFloat(), 0f..100f, { vm.setBassBoost(it.roundToInt()) }, hint = "depende del teléfono")
        }
        Plate("DAC Hi-Res", note = "Solo para tus archivos. Spotify no entrega su audio a otras apps.") {
            val d = s.dac
            Say("Sobremuestreo", bold = true, size = 16, modifier = Modifier.padding(bottom = 8.dp))
            KeyRow(listOf(1 to "Nativo", 2 to "2×", 4 to "4×"), d.oversample) { vm.setDac(d.copy(oversample = it)) }
            Spacer(Modifier.height(14.dp))
            Say("Filtro de reconstrucción", bold = true, size = 16, modifier = Modifier.padding(bottom = 8.dp))
            KeyRow(DacFilter.entries.map { it to it.label }, d.filter) { vm.setDac(d.copy(filter = it)) }
            Say(d.filter.hint, Nx.Dim, 14, Modifier.padding(top = 6.dp, bottom = 12.dp))
            DacSlider("Válvula", "armónicos cálidos", d.tube, 1.0) { vm.setDac(d.copy(tube = it)) }
            DacSlider("Escena de sala", "para audífonos", d.crossfeed, 1.0) { vm.setDac(d.copy(crossfeed = it)) }
            DacSlider("Ancho", "100 % = original", d.width, 2.0, 1.0) { vm.setDac(d.copy(width = it)) }
            if (out.format != "—") Say("Cadena: ${out.format}", Nx.Glow, 14, Modifier.padding(top = 4.dp))
        }
    }
}

/** Aplica al soltar: cambiar el DAC reabre la salida de audio. */
@Composable
private fun DacSlider(label: String, hint: String, value: Double, max: Double, origin: Double = 0.0, onSet: (Double) -> Unit) {
    var live by remember(value) { mutableStateOf(value.toFloat()) }
    FaderSlider(label, "${(live * 100).roundToInt()} %", live, 0f..max.toFloat(), { live = (it * 20).roundToInt() / 20f }, hint = hint, origin = origin.toFloat(), onDone = { onSet(live.toDouble()) })
}

// ── Parlantes ───────────────────────────────────────────────────────────────

@UnstableApi
@Composable
private fun ParlantesTab(vm: EqViewModel, out: Outside, act: Actions) {
    val sp = vm.speaker
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Title("Parlantes", 22, Modifier.padding(start = 6.dp, top = 8.dp))
        Column(Modifier.fillMaxWidth().hullPlate().padding(horizontal = 18.dp, vertical = 16.dp)) {
            Say("Conectado ahora", Nx.Glow, 14, bold = true)
            Say(sp.name, size = 24, bold = true, lines = 1)
            Say(if (vm.fresh == sp.name) "Es nuevo: partí con ${vm.s.presetName}. Cámbialo y quedará guardado." else "Preset ${vm.s.presetName}. Lo que ajustes queda guardado para este.", Nx.Dim, 15)
            Spacer(Modifier.height(12.dp))
            BatToggle("Protección de graves", if (sp.guard) "Corta lo que este parlante no alcanza a reproducir" else "Apagada: pasa todo el grave", sp.guard, vm::setGuard)
            if (sp.guard) FaderSlider("Grave más bajo", "${sp.floorHz.roundToInt()} Hz", sp.floorHz.toFloat(), SpeakerBook.FLOOR_MIN.toFloat()..SpeakerBook.FLOOR_MAX.toFloat(), { vm.setFloor(it.toDouble()) }, hint = "súbelo si distorsiona")
        }
        CalibPlate(vm, out, act)
        val others = vm.speakers.filter { it.id != sp.id }
        Plate("Guardados", note = if (others.isEmpty()) "Conecta otro parlante por Bluetooth y aparecerá aquí con su propio sonido." else "Al conectarlos cargan su sonido solos.") {
            for (o in others) Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Say(o.name, size = 17, bold = true, lines = 1)
                    Say(listOfNotNull(o.settings.presetName, if (o.guard) "desde ${o.floorHz.roundToInt()} Hz" else null, if (o.calibration.isNotEmpty()) "calibrado" else null).joinToString(" · "), Nx.Dim, 14, lines = 1)
                }
                TextButton(onClick = { vm.forgetSpeaker(o.id) }) { Text("Olvidar", color = Nx.Alert) }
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
            BatToggle("Corrección medida", "${sp.calibration.size} ajustes. Apágala para comparar", sp.calibrated, vm::useCalibration)
            CurveTrace(remember(sp.calibration) { EqMath.responseDb(sp.calibration, EqMath.DEFAULT_FS, etchFreqs) }, sp.calibrated, Modifier.fillMaxWidth().height(64.dp).padding(vertical = 6.dp))
        }
        if (c.busy) {
            Say("Midiendo posición ${c.takes.size + 1} de ${EqViewModel.TAKES}. Silencio y quieto, son 9 segundos.", Nx.Glow, 16, bold = true)
            Spacer(Modifier.height(10.dp)); KeyButton("Cancelar", vm::cancelMeasure, Modifier.fillMaxWidth())
        } else {
            val step = if (c.done) 0 else c.takes.size
            if (!c.done) Say(
                when (step) {
                    0 -> "Pon el parlante a volumen medio y el celular a unos 50 cm, con el micrófono apuntando a él. Sonará un barrido de grave a agudo."
                    1 -> "Primera lista. Mueve el celular unos 20 cm a la izquierda, a la misma distancia."
                    else -> "Falta una. Ahora unos 20 cm a la derecha del punto inicial."
                }, size = 16,
            )
            c.message?.let { Say(it, Nx.Glow, 15, Modifier.padding(top = 8.dp), bold = true) }
            Spacer(Modifier.height(12.dp))
            KeyButton(
                if (!out.hasSpectrum) "Permitir el micrófono" else if (step > 0) "Medir posición ${step + 1} de ${EqViewModel.TAKES}" else if (sp.calibration.isNotEmpty()) "Calibrar de nuevo" else "Empezar",
                if (!out.hasSpectrum) act.wakeSpectrum else vm::measure, Modifier.fillMaxWidth(), Face.LIT,
            )
            if (step > 0) { Spacer(Modifier.height(8.dp)); KeyButton("Empezar de cero", vm::cancelMeasure, Modifier.fillMaxWidth()) }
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
                Title("Ecualizador", 22)
                Say("Arrastra cada banda. Se suma a ${vm.s.presetName}.", Nx.Dim, 14, lines = 1)
            }
            KeyButton("Volver a cero", vm::resetBands)
        }
        Spacer(Modifier.height(10.dp))
        Column(Modifier.fillMaxWidth().weight(1f).hullPlate().padding(horizontal = 10.dp, vertical = 16.dp)) {
            CurveTrace(resp, true, Modifier.fillMaxWidth().height(84.dp).padding(horizontal = 8.dp))
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().weight(1f)) {
                EqMath.TEN_BANDS.forEachIndexed { i, f ->
                    val v = vm.s.bands[i]
                    val name = if (f >= 1000) "${(f / 1000).toInt()}k" else "${f.toInt()}"
                    Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Say(if (v == 0.0) "0" else fmt(v), if (v == 0.0) Nx.Dim else Nx.Glow, 13, bold = true, lines = 1)
                        EqFader(name, v, { n -> if (n != v) { if (n == 0.0) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); vm.setBand(i, n) } }, Modifier.weight(1f).fillMaxWidth())
                        Say(name, Nx.Text, 14, Modifier.padding(top = 4.dp), bold = true, lines = 1)
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

/** Fader vertical con escala y luz: la altura es la ganancia (±12 dB). */
@Composable
private fun EqFader(name: String, value: Double, onChange: (Double) -> Unit, modifier: Modifier) {
    val change by rememberUpdatedState(onChange)
    Canvas(
        modifier.semantics {
            contentDescription = "Banda $name hercios"; stateDescription = "${fmt(value)} decibeles"
            progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), -12f..12f, 47)
            setProgress { change(snapTone(it.toDouble())); true }
        }.pointerInput(Unit) {
            fun at(y: Float): Double { val u = ((y - size.height * 0.06f) / (size.height * 0.88f)).coerceIn(0f, 1f); return snapTone(12.0 - u * 24.0) }
            awaitEachGesture {
                val d = awaitFirstDown(); d.consume(); change(at(d.position.y))
                while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == d.id } ?: break; if (!c.pressed) break; c.consume(); change(at(c.position.y)) }
            }
        },
    ) {
        val w = size.width; val h = size.height; val x = w / 2; val g = 5.dp.toPx()
        fun y(v: Double) = (h * (0.06 + (12 - v) / 24 * 0.88)).toFloat()
        for (k in -4..4) { val yy = y(k * 3.0); val l = if (k == 0) w * .42f else w * .26f; drawLine(if (k == 0) Nx.Steel else Nx.SteelLo, Offset(x - l, yy), Offset(x + l, yy), 1.dp.toPx()) }
        drawRoundRect(Color.Black, Offset(x - g / 2, y(12.0) - g), Size(g, y(-12.0) - y(12.0) + 2 * g), CornerRadius(g / 2))
        val y0 = y(0.0); val yv = y(value)
        if (value != 0.0) {
            val c = if (value > 0) Nx.Glow else Nx.Lamp
            drawRoundRect(c.copy(alpha = 0.25f), Offset(x - g * 1.6f, minOf(y0, yv)), Size(g * 3.2f, abs(yv - y0)), CornerRadius(g))
            drawRect(c, Offset(x - g * .28f, minOf(y0, yv)), Size(g * .56f, abs(yv - y0)))
        }
        val cw = w * 0.80f; val ch = 22.dp.toPx(); val o = Offset(x - cw / 2, yv - ch / 2); val r = CornerRadius(3.dp.toPx())
        drawRoundRect(Color.Black.copy(alpha = 0.5f), o + Offset(0f, 3.dp.toPx()), Size(cw, ch), r)
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF79838A), Color(0xFFF2F4F3), Color(0xFFB9C0C3), Color(0xFF636C71)), o.y, o.y + ch), o, Size(cw, ch), r)
        drawRect(if (value == 0.0) Nx.Ink else Nx.Lamp, Offset(o.x + 3.dp.toPx(), yv - 1.2.dp.toPx()), Size(cw - 6.dp.toPx(), 2.4.dp.toPx()))
    }
}
