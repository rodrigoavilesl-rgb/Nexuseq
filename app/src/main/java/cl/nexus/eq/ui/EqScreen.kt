package cl.nexus.eq.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import cl.nexus.eq.BuildConfig
import cl.nexus.eq.dsp.DacFilter
import cl.nexus.eq.dsp.EqMath
import cl.nexus.eq.dsp.FilterSpec
import cl.nexus.eq.nowplaying.SpotifyLink
import cl.nexus.eq.nowplaying.Transport
import cl.nexus.eq.nowplaying.TransportState
import cl.nexus.eq.nowplaying.formatTime
import cl.nexus.eq.presets.Preset
import cl.nexus.eq.presets.Presets
import cl.nexus.eq.system.Dynamics
import cl.nexus.eq.system.RouteKind
import cl.nexus.eq.system.SoundEngine
import cl.nexus.eq.system.SoundRepo
import cl.nexus.eq.system.SpeakerBook
import cl.nexus.eq.system.linkNote
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** Lo que la pantalla necesita saber del exterior, refrescado por MainActivity. */
data class Outside(
    val links: Int = 0, val engineBands: Int = 0, val attenuationDb: Double = 0.0, val event: String = "",
    val format: String = "—", val hasNotifAccess: Boolean = true, val hasSpectrum: Boolean = false,
    /** Hay música saliendo del teléfono. */
    val playing: Boolean = false,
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
    // Las puertas del mueble son parte del ritual: solo aparecen si el equipo está apagado.
    val gates = remember { Animatable(if (gateAt >= 0f) gateAt else if (showGates && animate && vm.stage == 0) 0f else 1f) }
    LaunchedEffect(Unit) { if (gateAt < 0f && gates.value < 1f) { delay(500); gates.animateTo(1f, tween(1000, easing = FastOutSlowInEasing)) } }
    BackHandler(now != Tab.PUENTE) { go(if (now.inWorkshop) Tab.TALLER else Tab.PUENTE) }
    Box(Modifier.fillMaxSize().room()) {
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
        if (gates.value < 1f) CabinetDoors({ gates.value }, Modifier.fillMaxSize().pointerInput(Unit) { awaitEachGesture { awaitFirstDown() } })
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

/** Frente del equipo: vúmetros y dial tras el vidrio, tres selectores, la perilla de fuerza y una sola tecla con el paso siguiente. */
@UnstableApi
@Composable
private fun PuenteTab(vm: EqViewModel, out: Outside, levels: () -> FloatArray, act: Actions, animate: Boolean, goSounds: () -> Unit, goSpeaker: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val chain = remember(vm.s) { vm.s.chain() }
    val shape = remember(chain) { EqMath.responseDb(chain, EqMath.DEFAULT_FS, shapeFreqs).let { r -> FloatArray(r.size) { ((r[it] + 12) / 24).coerceIn(0.0, 1.0).toFloat() } } }
    val linked = out.links > 0 || (out.track?.source == "Archivo local" && out.track.playing)
    val on = vm.stage == SoundRepo.FULL
    // Las ampolletas tardan en calentar: la luz sube lento, un tramo por paso.
    val light by animateFloatAsState(vm.stage / 4f, tween(if (animate) 900 else 0), label = "luz")
    val st = rememberReceiver(levels, { light }, animate)
    LaunchedEffect(vm.stage) { if (vm.igniting) haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 4.dp, vertical = 4.dp)) {
        // Mueble de nogal por los cuatro lados; el frente va embutido.
        Column(
            Modifier.fillMaxWidth().clip(Nx.Cut).background(Nx.Walnut)
                .background(Brush.verticalGradient(listOf(Color(0x40FFE6C0), Color.Transparent, Color(0x55000000))))
                .border(1.dp, Color(0xFF2A170B), Nx.Cut).padding(horizontal = 11.dp, vertical = 12.dp),
        ) {
            Column(Modifier.fillMaxWidth().drawBehind { drawRect(Color.Black.copy(alpha = 0.6f), Offset(-2.dp.toPx(), -2.dp.toPx()), Size(size.width + 4.dp.toPx(), size.height + 4.dp.toPx())) }.background(Nx.AluFace).background(Nx.Brushed)) {
                Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp).height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("NEXUS", color = Nx.Ink, fontSize = 21.sp, fontFamily = Nx.Panel, fontWeight = FontWeight.Bold, letterSpacing = 4.sp)
                    Say("Amplificador estéreo", Nx.InkDim, 13, Modifier.padding(start = 8.dp).weight(1f), lines = 1)
                    if (on && !vm.igniting) SmallKey("Apagar", vm::shutDown) else Canvas(Modifier.size(20.dp)) { screw(center, 5.dp.toPx()) }
                }
                Window(vm, out, st, shape, { light }, act)
                Spacer(Modifier.height(6.dp))
                val song = out.track?.takeIf { linked }
                Station(1, if (out.links > 0 || !linked) "Spotify" else "Archivo", song?.let { listOf(it.title, it.artist).filter(String::isNotBlank).joinToString(" · ") } ?: if (linked) "Enlazado" else "Toca para abrir", linked && vm.stage >= 1, !linked, act.openSpotify) {
                    if (linked) { val tr = out.transport ?: SpotifyLink.transport(); MediaKey(if (out.playing) "Pausa" else "Tocar", if (out.playing) 1 else 0, tr.onPlayPause); MediaKey("Siguiente", 2, tr.onNext) }
                }
                Station(2, "Parlante", vm.speaker.name, vm.stage >= 2, false, goSpeaker) { Change() }
                Station(3, "Sonido", vm.s.presetName, vm.stage >= 3, false, goSounds) { Change() }
                Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 12.dp, top = 4.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.width(122.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Knob("Fuerza del preset", "${vm.s.strength} %", vm.s.strength.toFloat(), 50f..200f, { v ->
                            val n = ((v / 10).roundToInt() * 10).coerceIn(50, 200)
                            if (n != vm.s.strength) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); vm.setStrength(n) }
                        }, vm.stage >= 4, Modifier.size(112.dp))
                        Say("Fuerza ${vm.s.strength} %", Nx.Ink, 14, bold = true, lines = 1)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        when {
                            vm.igniting || (linked && !on) -> PowerKey(vm.igniting, vm.stage, vm::ignite, vm::charge)
                            on && linked -> {
                                CompareBar(vm)
                                val n = vm.speaker.clean; val full = n >= SoundEngine.MAX_CLEAN
                                KeyButton(if (full) "Limpieza al máximo" else "¿Satura? Limpiar", { if (!full) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); vm.setClean(n + 1) } }, Modifier.fillMaxWidth().height(52.dp))
                            }
                            else -> KeyButton(if (on) "Pon música en Spotify" else "Paso 1: abrir Spotify", act.openSpotify, Modifier.fillMaxWidth().height(66.dp), Face.LIT)
                        }
                    }
                }
            }
        }
        if (!linked) { Spacer(Modifier.height(10.dp)); LinkHelp() }
        if (vm.rivals.isNotEmpty()) { Spacer(Modifier.height(10.dp)); Say("Tienes otra versión de NEXUS.EQ instalada. Desinstálala: las dos se enganchan a la misma música y el sonido se ensucia. Sus curvas ya están en Sonidos, Clásicos 2.5.", Nx.Lamp, 15, Modifier.padding(horizontal = 8.dp)) }
        Spacer(Modifier.height(10.dp))
        val a = vm.artist
        if (out.links > 0 && a != null) Plate(null) { BatToggle("Siempre ${vm.s.presetName} con $a", "Cuando suene este artista, el sonido se pone solo", vm.byArtist, vm::pinArtist) }
        else if (out.links > 0 && out.track == null) Plate("Ver la canción aquí", note = "En Spotify entra a Configuración, Reproducción, y activa «Estado de transmisión del dispositivo». Así verás la canción y podrás dejar un sonido fijo por artista.") { KeyButton("Abrir Spotify", act.openSpotify, Modifier.fillMaxWidth()) }
        if (out.track != null && out.transport?.onSeek != null) { Spacer(Modifier.height(10.dp)); TrackPlate(out, act) }
    }
}

private val CALLS = listOf("Enlace estable", "Parlante en línea", "Sonido cargado", "Fuerza total")

@Composable
private fun SmallKey(text: String, onClick: () -> Unit) = Box(
    Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center,
) {
    Box(Modifier.clip(Nx.CutSm).background(Nx.SteelFace).border(1.dp, Color(0xFF6E6148), Nx.CutSm).padding(horizontal = 10.dp, vertical = 6.dp)) { Say(text, Nx.Ink, 14, bold = true, lines = 1) }
}

/** Todo lo iluminado va tras un solo vidrio negro: vúmetros, dial, nombre del sonido y luces de aviso. */
@Composable
private fun Window(vm: EqViewModel, out: Outside, st: ReceiverState, shape: FloatArray, light: () -> Float, act: Actions) {
    val calibrated = vm.speaker.calibration.isNotEmpty() && vm.speaker.calibrated
    val text = when { vm.igniting -> CALLS[vm.stage.coerceIn(1, 4) - 1]; vm.stage == 0 -> "En espera"; vm.comparing -> "Original"; else -> vm.s.presetName }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp)
            .drawBehind { glassWindow(Rect(2.dp.toPx(), 2.dp.toPx(), size.width - 2.dp.toPx(), size.height - 2.dp.toPx())) }
            .padding(10.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(112.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NeedleMeter(st, false, "Graves", light, Modifier.weight(1f).fillMaxHeight())
            NeedleMeter(st, true, "Agudos", light, Modifier.weight(1f).fillMaxHeight())
        }
        TunerDial(st, shape, light, Modifier.fillMaxWidth().height(82.dp).padding(top = 10.dp).semantics { contentDescription = "Espectro de la música y curva del ecualizador" })
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Lit(text, 21, Modifier.weight(1f), if (vm.stage == 0) Nx.Glow.copy(alpha = 0.55f) else if (vm.igniting) Nx.Lamp else Nx.Glow)
            if (vm.stage == SoundRepo.FULL && vm.speaker.clean > 0) Say("Limpieza ${vm.speaker.clean} de ${SoundEngine.MAX_CLEAN}", Nx.Beam, 14, Modifier.padding(start = 8.dp), lines = 1)
        }
        Row(Modifier.fillMaxWidth().padding(top = 5.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Pilot("Protección", vm.speaker.guard && vm.stage >= 2); Pilot("Calibrado", calibrated && vm.stage >= 2)
            Pilot("Refuerzo", vm.s.boosted && vm.stage >= 4, Nx.Alert); Pilot(if (out.engineBands > 0) "${out.engineBands} bandas" else "Bandas", out.engineBands > 0 && vm.stage >= 3)
        }
        if (!out.hasSpectrum && vm.stage == SoundRepo.FULL) TextButton(onClick = act.wakeSpectrum) { Say("Activar las agujas", Nx.Lamp, 15, bold = true) }
    }
}

/** Luz piloto con su nombre. */
@Composable
private fun Pilot(text: String, on: Boolean, color: Color = Nx.Lamp) = Row(Modifier.semantics(mergeDescendants = true) { stateDescription = if (on) "encendido" else "apagado" }, verticalAlignment = Alignment.CenterVertically) {
    Canvas(Modifier.size(9.dp)) { if (on) drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.8f), Color.Transparent), center, size.width), size.width); drawCircle(if (on) color else Color(0xFF3A3024), size.width * 0.34f) }
    Say(text, if (on) Nx.Text else Color(0xFF8A7F6D), 13, Modifier.padding(start = 3.dp), lines = 1)
}

/** Un paso de la secuencia: palanca, nombre serigrafiado y su ventanilla iluminada. El texto largo se desliza. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun Station(num: Int, name: String, value: String, lit: Boolean, waiting: Boolean, onTap: () -> Unit, keys: @Composable () -> Unit) {
    val u by animateFloatAsState(if (lit) 1f else 0f, tween(140), label = name)
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onTap).padding(horizontal = 12.dp).height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.width(32.dp).fillMaxHeight().semantics { contentDescription = "Paso $num"; stateDescription = if (lit) "encendido" else "apagado" }) { batSwitch(Offset(12.dp.toPx(), size.height / 2), 9.5.dp.toPx(), u) }
        Say(name, Nx.Ink, 15, Modifier.width(66.dp), bold = true, lines = 1)
        Box(
            Modifier.weight(1f).height(34.dp).clip(Nx.CutSm).background(Nx.Glass)
                .drawBehind { drawRect(Brush.verticalGradient(listOf(Color.Transparent, Nx.Lamp.copy(alpha = 0.26f * u)))) }
                .border(1.dp, Color(0xFF7D6F54), Nx.CutSm).padding(horizontal = 10.dp), contentAlignment = Alignment.CenterStart,
        ) { Say(value, if (lit) Nx.Glow else if (waiting) Nx.Lamp else Nx.Dim, 17, Modifier.basicMarquee(iterations = Int.MAX_VALUE), bold = true, lines = 1) }
        keys()
    }
}

@Composable
private fun Change() = Box(Modifier.padding(start = 8.dp).clip(Nx.CutSm).background(Nx.SteelFace).border(1.dp, Color(0xFF6E6148), Nx.CutSm).padding(horizontal = 9.dp, vertical = 6.dp)) { Say("Cambiar", Nx.Ink, 14, bold = true, lines = 1) }

/** Tecla de transporte. [icon]: 0 tocar, 1 pausa, 2 siguiente. */
@Composable
private fun MediaKey(label: String, icon: Int, onClick: () -> Unit) = Box(Modifier.padding(start = 4.dp).width(44.dp).height(48.dp).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
    Canvas(Modifier.width(40.dp).height(34.dp).clip(Nx.CutSm).background(Nx.SteelFace).border(1.dp, Color(0xFF6E6148), Nx.CutSm)) {
        val u = 7.dp.toPx(); val c = center
        fun tri(x: Float) = drawPath(Path().apply { moveTo(x - u * .8f, c.y - u); lineTo(x + u * .9f, c.y); lineTo(x - u * .8f, c.y + u); close() }, Nx.Ink)
        when (icon) {
            0 -> tri(c.x)
            1 -> for (d in listOf(-1, 1)) drawRect(Nx.Ink, Offset(c.x + d * u * .62f - u * .28f, c.y - u), Size(u * .56f, 2 * u))
            else -> { tri(c.x - u * .3f); drawRect(Nx.Ink, Offset(c.x + u * .75f, c.y - u), Size(u * .4f, 2 * u)) }
        }
    }
}

/** Tecla de encendido: se mantiene hasta que el filo se llena de luz. Con lector de pantalla basta un toque. */
@Composable
private fun PowerKey(igniting: Boolean, stage: Int, onFire: () -> Unit, onCharge: (Boolean) -> Unit) {
    val fire by rememberUpdatedState(onFire); val charge by rememberUpdatedState(onCharge); val busy by rememberUpdatedState(igniting)
    val haptic = LocalHapticFeedback.current
    val fill = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(igniting) { if (!igniting) fill.snapTo(0f) }
    Box(
        Modifier.fillMaxWidth().height(76.dp).clip(Nx.CutSm).drawBehind {
            drawRect(Brush.verticalGradient(listOf(Color(0xFF3A3129), Color(0xFF16120E)))); drawRect(Nx.Brushed)
            val u = if (igniting) stage / 4f else fill.value; val h = 4.dp.toPx(); val m = 10.dp.toPx(); val w = size.width - 2 * m; val y = size.height - 12.dp.toPx()
            drawRoundRect(Color(0xFF0A0806), Offset(m, y), Size(w, h), CornerRadius(h / 2))
            if (u > 0f) { drawRoundRect(Nx.Lamp.copy(alpha = 0.25f), Offset(m - h, y - h), Size(w * u + 2 * h, h * 3), CornerRadius(h * 1.5f)); drawRoundRect(Nx.Glow, Offset(m, y), Size(w * u, h), CornerRadius(h / 2)) }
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
    ) { Say(if (igniting) "Encendiendo" else "Mantén para encender", if (igniting) Nx.Glow else Nx.Text, 16, Modifier.padding(bottom = 10.dp), bold = true, lines = 1) }
}

@Composable
private fun LinkHelp() {
    Say("Pon una canción y entra a Configuración, Calidad del audio, Ecualizador. Spotify te traerá de vuelta con el enlace hecho.", Nx.Dim, 15, Modifier.padding(horizontal = 6.dp))
}

// ── Taller ──────────────────────────────────────────────────────────────────

@UnstableApi
@Composable
private fun TallerTab(vm: EqViewModel, out: Outside, act: Actions, go: (Tab) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.padding(start = 6.dp, top = 8.dp)) { Title("Taller", 22); Say("Ajustes finos. No hace falta entrar para escuchar.", Nx.Dim, 15) }
        Plate(null) { BatToggle("Sonidos de encendido", "Uno distinto al activar cada paso", vm.fxOn, vm::setFx) }
        for ((t, d) in listOf(Tab.PARLANTES to "Limpieza de graves, protección y calibración", Tab.FORJA to "Tono, potencia y DAC Hi-Res", Tab.ORGANO to "10 bandas, una por una")) {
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
        if (c.running) Say(if (c.radio) "Ahora: radio a pilas" else "Ahora: tu sonido", if (c.radio) Nx.Lamp else Nx.Glow, 20, bold = true, modifier = Modifier.padding(vertical = 12.dp))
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
        Modifier.fillMaxWidth().height(52.dp).clip(Nx.CutSm)
            .background(if (on) Nx.GlowFace else Brush.verticalGradient(listOf(Color(0xFF3A3129), Color(0xFF16120E))))
            .semantics { role = Role.Button; contentDescription = "Comparar con el original"; onClick("alternar") { vm.compare(!vm.comparing); true } }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(); vm.compare(true); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    try { waitForUpOrCancellation() } finally { vm.compare(false) }
                }
            },
        contentAlignment = Alignment.Center,
    ) { Say(if (on) "Suena el original" else "Mantén: oír original", if (on) Color.White else Nx.Text, 16, bold = true, lines = 1) }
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
        FaderSlider(formatTime(pos.toLong()), if (st.durationMs > 0) formatTime(st.durationMs) else "--:--", pos, 0f..dur, { drag = it }, onDone = { drag?.let { tr.onSeek?.invoke(it.toLong()) }; drag = null })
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

@Composable
private fun SonidosTab(vm: EqViewModel, onDone: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    var cat by rememberSaveable { mutableStateOf(QUICK) }
    var saving by remember { mutableStateOf(false) }
    val list = if (cat == MINE) vm.customPresets else if (cat == QUICK) Presets.QUICK.mapNotNull(Presets::byId) else listOfNotNull(Presets.byId("plano")) + Presets.all.filter { it.category == cat }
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
        val a = vm.artist
        if (a != null) Box(Modifier.padding(horizontal = 18.dp)) { BatToggle("Siempre con $a", if (vm.byArtist) "${vm.s.presetName} se pone solo cuando suena" else "Fija ${vm.s.presetName} para este artista", vm.byArtist, vm::pinArtist) }
        KeyButton("Listo: ${vm.s.presetName}", onDone, Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), Face.LIT)
    }
    if (saving) SaveDialog(vm, { saving = false }) { saving = false; cat = MINE }
}

@Composable
private fun PresetRow(p: Preset, on: Boolean, onDelete: (() -> Unit)?, onPick: () -> Unit) {
    val resp = remember(p) { EqMath.responseDb(p.filters, EqMath.DEFAULT_FS, etchFreqs) }
    Row(
        Modifier.fillMaxWidth().clip(Nx.Cut).background(if (on) Brush.horizontalGradient(listOf(Color(0xFF4A3216), Nx.Hull)) else Brush.verticalGradient(listOf(Nx.HullHi, Nx.HullLo)))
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
        Plate("Modo fiesta", note = "El de la 2.5: más grave, más ancho y más fuerte. Ahora con el nivel controlado para que no recorte.") {
            KeyButton(if (vm.party) "Quitar" else "Activar", { vm.setParty(!vm.party) }, Modifier.fillMaxWidth(), if (vm.party) Face.STEEL else Face.LIT)
            if (s.boosted && !vm.party) { Spacer(Modifier.height(8.dp)); KeyButton("Quitar todos los refuerzos", { vm.setParty(false) }, Modifier.fillMaxWidth()) }
        }
        Plate("Potencia") {
            FaderSlider("Fuerza", "${s.strength} %", s.strength.toFloat(), 50f..200f, { vm.setStrength(it.roundToInt()) }, hint = "del preset", origin = 100f)
            FaderSlider("Amplificador", "${fmt(s.amp)} dB", s.amp.toFloat(), 0f..MAX_AMP_DB.toFloat(), { vm.setAmp(it.toDouble()) }, hint = "sobre el volumen del teléfono")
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
            FaderSlider("Refuerzo grave", "${s.bassBoost} %", s.bassBoost.toFloat(), 0f..100f, { vm.setBassBoost(it.roundToInt()) }, hint = "con margen descontado")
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
            Spacer(Modifier.height(10.dp))
            Say("Diagnóstico", Nx.Glow, 14, bold = true)
            Say(linkNote(sp), Nx.Dim, 15)
            Spacer(Modifier.height(12.dp))
            Say("Limpieza", bold = true, size = 17)
            Say("Si satura, súbela de a un paso hasta que suene limpio. Frena el grave fuerte y baja un poco el nivel.", Nx.Dim, 15, Modifier.padding(bottom = 8.dp))
            KeyRow((0..SoundEngine.MAX_CLEAN).map { it to if (it == 0) "No" else "$it" }, sp.clean, vm::setClean)
            Spacer(Modifier.height(8.dp))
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
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF8C7F66), Color(0xFFFAF3E4), Color(0xFFD3C7AC), Color(0xFF7A6D54)), o.y, o.y + ch), o, Size(cw, ch), r)
        drawRect(if (value == 0.0) Nx.Ink else Nx.Lamp, Offset(o.x + 3.dp.toPx(), yv - 1.2.dp.toPx()), Size(cw - 6.dp.toPx(), 2.4.dp.toPx()))
    }
}
