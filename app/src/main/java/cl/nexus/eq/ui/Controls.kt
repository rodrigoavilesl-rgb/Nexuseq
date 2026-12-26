package cl.nexus.eq.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

fun fmt(v: Double) = (if (v > 0.04) "+" else if (v < -0.04) "−" else "") + "%.1f".format(kotlin.math.abs(v)).replace('.', ',')

@Composable
fun Say(text: String, color: Color = Nx.Text, size: Int = 15, modifier: Modifier = Modifier, bold: Boolean = false, align: TextAlign? = null, lines: Int = Int.MAX_VALUE) =
    Text(text, modifier, color, size.sp, fontFamily = Nx.Body, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, lineHeight = (size * 1.28f).sp, textAlign = align, maxLines = lines, overflow = TextOverflow.Ellipsis)

/** Rótulo serigrafiado, como el nombre de un equipo en su frente. */
@Composable
fun Title(text: String, size: Int, modifier: Modifier = Modifier, color: Color = Nx.SteelHi, lines: Int = 1) =
    Text(text, modifier, color, size.sp, fontFamily = Nx.Panel, letterSpacing = 0.5.sp, maxLines = lines, overflow = TextOverflow.Ellipsis, lineHeight = (size * 1.2f).sp)

/** Texto iluminado desde atrás, sobre vidrio negro. */
@Composable
fun Lit(text: String, size: Int, modifier: Modifier = Modifier, color: Color = Nx.Glow, align: TextAlign? = null) =
    Text(text, modifier, style = TextStyle(color = color, fontFamily = Nx.Panel, fontSize = size.sp, lineHeight = (size * 1.2f).sp, shadow = Shadow(color.copy(alpha = 0.55f), Offset.Zero, 16f)), textAlign = align, maxLines = 1, overflow = TextOverflow.Ellipsis)

/** Tornillo de ranura, como los del frente de un equipo antiguo. */
fun DrawScope.screw(c: Offset, r: Float, turn: Float = 0.5f) {
    drawCircle(Color.Black.copy(alpha = 0.35f), r * 1.15f, c + Offset(0f, r * 0.15f))
    drawCircle(Brush.verticalGradient(listOf(Color(0xFFF6EDDB), Color(0xFF8F8268)), c.y - r, c.y + r), r, c)
    val d = Offset(r * 0.8f * cos(turn), r * 0.8f * sin(turn)); drawLine(Color(0xFF3B3324), c - d, c + d, r * 0.28f)
}

/** Panel de metal anodizado negro con filo champaña. */
fun Modifier.hullPlate(): Modifier = this
    .clip(Nx.Cut)
    .background(Brush.verticalGradient(listOf(Nx.HullHi, Nx.Hull, Nx.HullLo)))
    .background(Nx.Brushed)
    .border(1.dp, Nx.SteelEdge, Nx.Cut)

@Composable
fun Plate(title: String?, modifier: Modifier = Modifier, note: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().hullPlate().padding(horizontal = 18.dp, vertical = 16.dp)) {
        if (title != null) {
            Title(title, 20)
            if (note != null) Say(note, Nx.Dim, 14, Modifier.padding(top = 2.dp))
            Spacer(Modifier.height(12.dp))
        }
        content()
    }
}

enum class Face { LIT, STEEL }

/** Tecla de equipo: LIT es la principal, iluminada desde dentro; STEEL, plateada. */
@Composable
fun KeyButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, face: Face = Face.STEEL) {
    val lit = face == Face.LIT
    Box(
        modifier.defaultMinSize(minHeight = 48.dp).clip(Nx.CutSm).background(if (lit) Nx.GlowFace else Nx.SteelFace).background(Nx.Brushed)
            .border(1.dp, if (lit) Nx.Glow.copy(alpha = 0.75f) else Color(0xFF6E6148), Nx.CutSm)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Say(text, if (lit) Color.White else Nx.Ink, 16, bold = true, align = TextAlign.Center) }
}

/** Teclera de selección: la elegida queda hundida y con su luz encendida. */
@Composable
fun <T> KeyRow(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(Nx.CutSm).background(Color(0xFF15120E)).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for ((v, label) in options) {
            val on = v == selected
            Column(
                Modifier.weight(1f).height(48.dp).clip(Nx.CutSm)
                    .background(if (on) Brush.verticalGradient(listOf(Color(0xFF9A8B6B), Color(0xFFC9BB9B))) else Nx.SteelFace).background(Nx.Brushed)
                    .selectable(on, role = Role.RadioButton) { onSelect(v) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Canvas(Modifier.width(26.dp).height(7.dp)) {
                    if (on) drawRect(Brush.radialGradient(listOf(Nx.Lamp.copy(alpha = 0.8f), Color.Transparent), center, size.width * 0.8f), Offset(-size.width * .3f, -size.height), Size(size.width * 1.6f, size.height * 3))
                    drawRoundRect(if (on) Nx.Lamp else Color(0xFF3C2C1A), Offset(0f, size.height * .2f), Size(size.width, size.height * .6f), CornerRadius(2f))
                }
                Say(label, Nx.Ink, 15, Modifier.padding(top = 3.dp), bold = true, align = TextAlign.Center, lines = 1)
            }
        }
    }
}

/** Interruptor de palanca metálica. [u] 0 = abajo, 1 = arriba. */
fun DrawScope.batSwitch(c: Offset, r: Float, u: Float) {
    drawCircle(Color.Black.copy(alpha = 0.35f), r * 1.08f, c + Offset(0f, r * 0.12f))
    val nut = Path(); for (i in 0..5) { val a = Math.PI / 3 * i; val x = c.x + r * cos(a).toFloat(); val y = c.y + r * sin(a).toFloat(); if (i == 0) nut.moveTo(x, y) else nut.lineTo(x, y) }
    nut.close(); drawPath(nut, Nx.SteelFace); drawPath(nut, Color(0xFF6E6148), style = Stroke(1.dp.toPx()))
    drawCircle(Color(0xFF1C1812), r * 0.52f, c)
    val dy = r * 1.25f * (1 - 2 * u); val tip = c + Offset(0f, dy)
    drawLine(Color(0xFF7A6E58), c, tip, r * 0.62f, StrokeCap.Round)
    drawLine(Color(0xFFF2EADA), c - Offset(r * 0.10f, 0f), tip - Offset(r * 0.10f, 0f), r * 0.30f, StrokeCap.Round)
    drawCircle(Brush.radialGradient(listOf(Color.White, Color(0xFFC6B999), Color(0xFF7C6F56)), tip - Offset(r * .15f, r * .2f), r * 0.75f), r * 0.50f, tip)
}

@Composable
fun BatToggle(title: String, hint: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val u by animateFloatAsState(if (on) 1f else 0f, tween(130), label = title)
    Row(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = 62.dp).toggleable(on, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) { Say(title, bold = true, size = 17); Say(hint, Nx.Dim, 15) }
        Spacer(Modifier.width(12.dp))
        Canvas(Modifier.width(52.dp).height(56.dp)) {
            val led = Offset(size.width - 6.dp.toPx(), 9.dp.toPx())
            if (on) drawCircle(Brush.radialGradient(listOf(Nx.Glow.copy(alpha = 0.7f), Color.Transparent), led, 13.dp.toPx()), 13.dp.toPx(), led)
            drawCircle(if (on) Nx.Glow else Nx.GlowLo, 3.5.dp.toPx(), led)
            batSwitch(Offset(size.width * 0.42f, size.height / 2), 12.dp.toPx(), u)
        }
    }
}

/** Deslizador de consola con capuchón metálico. [origin] = valor desde donde se llena la ranura. */
@Composable
fun FaderSlider(
    label: String, valueText: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit,
    modifier: Modifier = Modifier, hint: String? = null, origin: Float = range.start, onDone: () -> Unit = {},
) {
    val change by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    val span = range.endInclusive - range.start
    Column(
        modifier.fillMaxWidth().semantics(mergeDescendants = true) {
            contentDescription = label; stateDescription = valueText
            progressBarRangeInfo = ProgressBarRangeInfo(value, range)
            setProgress { change(it.coerceIn(range)); done(); true }
        },
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Say(label, bold = true, size = 16)
            if (hint != null) Say(hint, Nx.Dim, 14, Modifier.padding(start = 8.dp).weight(1f), lines = 1) else Spacer(Modifier.weight(1f))
            Say(valueText, if (value == origin) Nx.Dim else Nx.Glow, 17, bold = true, lines = 1)
        }
        Canvas(
            Modifier.fillMaxWidth().height(46.dp).pointerInput(range) {
                val pad = 18.dp.toPx()
                fun at(x: Float) = (range.start + ((x - pad) / (size.width - 2 * pad)).coerceIn(0f, 1f) * span)
                awaitEachGesture {
                    val down = awaitFirstDown()
                    // Solo toma el control si el dedo va en horizontal; en vertical la página sigue desplazándose.
                    val slop = awaitHorizontalTouchSlopOrCancellation(down.id) { ch, _ -> ch.consume(); change(at(ch.position.x)) }
                    if (slop != null) { horizontalDrag(slop.id) { it.consume(); change(at(it.position.x)) }; done() }
                }
            },
        ) {
            val pad = 18.dp.toPx(); val w = size.width - 2 * pad; val y = size.height / 2; val h = 7.dp.toPx()
            fun x(v: Float) = pad + (v - range.start) / span * w
            drawRoundRect(Color.Black, Offset(pad - h, y - h / 2), Size(w + 2 * h, h), CornerRadius(h / 2))
            drawRoundRect(Nx.SteelLo, Offset(pad - h, y - h / 2), Size(w + 2 * h, h), CornerRadius(h / 2), style = Stroke(1.dp.toPx()))
            for (i in 0..12) { val tx = pad + w * i / 12; drawLine(Nx.SteelLo, Offset(tx, y + h * 1.3f), Offset(tx, y + h * if (i % 3 == 0) 2.1f else 1.7f), 1.dp.toPx()) }
            val a = x(origin.coerceIn(range)); val b = x(value)
            if (a != b) {
                val c = if (b > a) Nx.Glow else Nx.Lamp
                drawRoundRect(c.copy(alpha = 0.25f), Offset(minOf(a, b), y - h), Size(kotlin.math.abs(b - a), h * 2), CornerRadius(h))
                drawRoundRect(c, Offset(minOf(a, b), y - h / 4), Size(kotlin.math.abs(b - a), h / 2), CornerRadius(h / 4))
            }
            val cw = 20.dp.toPx(); val ch = 32.dp.toPx(); val o = Offset(b - cw / 2, y - ch / 2)
            drawRoundRect(Color.Black.copy(alpha = 0.5f), o + Offset(0f, 3.dp.toPx()), Size(cw, ch), CornerRadius(3.dp.toPx()))
            drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF8C7F66), Color(0xFFFAF3E4), Color(0xFFD3C7AC), Color(0xFF7A6D54)), o.x, o.x + cw), o, Size(cw, ch), CornerRadius(3.dp.toPx()))
            drawRect(if (value == origin) Nx.Ink else Nx.Lamp, Offset(b - 1.2.dp.toPx(), o.y + 3.dp.toPx()), Size(2.4.dp.toPx(), ch - 6.dp.toPx()))
        }
    }
}

/** Curva de un preset, dibujada por el haz. */
@Composable
fun CurveTrace(resp: DoubleArray, on: Boolean, modifier: Modifier) {
    val line = remember(resp) { Path() }
    Canvas(modifier) {
        val range = 9.0
        fun y(db: Double) = (size.height / 2 - (db.coerceIn(-range, range) / range) * (size.height / 2 - 2)).toFloat()
        drawLine(Nx.SteelLo.copy(alpha = 0.6f), Offset(0f, y(0.0)), Offset(size.width, y(0.0)), 1f)
        line.reset()
        resp.forEachIndexed { i, d -> val x = size.width * i / (resp.size - 1); if (i == 0) line.moveTo(x, y(d)) else line.lineTo(x, y(d)) }
        if (on) drawPath(line, Nx.Beam.copy(alpha = 0.25f), style = Stroke(6.dp.toPx()))
        drawPath(line, if (on) Nx.Beam else Nx.Steel, style = Stroke(2.dp.toPx()))
    }
}

/** Perilla de aluminio macizo. Se gira arrastrando alrededor o hacia arriba y abajo. */
@Composable
fun Knob(label: String, valueText: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit, lit: Boolean, modifier: Modifier = Modifier) {
    val change by rememberUpdatedState(onChange); val now by rememberUpdatedState(value)
    val span = range.endInclusive - range.start
    Canvas(
        modifier.semantics {
            contentDescription = label; stateDescription = valueText
            progressBarRangeInfo = ProgressBarRangeInfo(value, range); setProgress { change(it.coerceIn(range)); true }
        }.pointerInput(range) {
            awaitEachGesture {
                val d = awaitFirstDown(); d.consume(); var u = (now - range.start) / span; var last = d.position
                while (true) {
                    val e = awaitPointerEvent(); val p = e.changes.firstOrNull { it.id == d.id } ?: break; if (!p.pressed) break
                    val a = last - Offset(size.width / 2f, size.height / 2f); val b = p.position - Offset(size.width / 2f, size.height / 2f)
                    // Cerca del centro el ángulo salta: ahí cuenta el arrastre vertical.
                    val near = minOf(a.getDistance(), b.getDistance()) < size.width * 0.18f
                    val turn = if (near) (last.y - p.position.y) / size.height else kotlin.math.atan2(a.x * b.y - a.y * b.x, a.x * b.x + a.y * b.y) / KNOB_SWEEP
                    u = (u + turn).coerceIn(0f, 1f); last = p.position; p.consume(); change(range.start + u * span)
                }
            }
        },
    ) {
        val c = center; val out = size.minDimension / 2; val r = out * 0.76f; val u = ((value - range.start) / span).coerceIn(0f, 1f)
        fun dir(v: Float): Offset { val a = (Math.PI / 2).toFloat() + (2 * Math.PI.toFloat() - KNOB_SWEEP) / 2 + v * KNOB_SWEEP; return Offset(cos(a), sin(a)) }
        for (i in 0..20) { val v = i / 20f; val on = lit && v <= u + 0.001f; drawLine(if (on) Color(0xFFB4400F) else Nx.InkDim, c + dir(v) * (out * 0.86f), c + dir(v) * (out * if (i % 5 == 0) 0.99f else 0.94f), (if (on) 2.2f else 1.2f).dp.toPx()) }
        drawCircle(Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent), c + Offset(0f, r * 0.16f), r * 1.18f), r * 1.18f, c + Offset(0f, r * 0.16f))
        drawCircle(Brush.verticalGradient(listOf(Color(0xFFFBF4E6), Color(0xFF8B7E64)), c.y - r, c.y + r), r, c)
        for (i in 0 until 72) { val a = i * Math.PI.toFloat() / 36 + u * KNOB_SWEEP; val d = Offset(cos(a), sin(a)); drawLine(Color(0x552B2417), c + d * (r * 0.90f), c + d * (r * 0.995f), 1.dp.toPx()) }
        // Torneado: el brillo gira en abanico, como en el metal de verdad.
        val f = r * 0.88f
        drawCircle(Brush.sweepGradient(listOf(Color(0xFFCDBF9F), Color(0xFFFDF8EC), Color(0xFFC2B391), Color(0xFFE9DEC5), Color(0xFFB8A985), Color(0xFFFBF5E7), Color(0xFFC6B897), Color(0xFFE4D8BD), Color(0xFFCDBF9F)), c), f, c)
        for (k in 1..5) drawCircle(Color(0x142B2417), f * k / 5.6f, c, style = Stroke(1f))
        drawCircle(Color(0x66FFFFFF), f, c, style = Stroke(1.dp.toPx()))
        val d = dir(u); drawLine(Color(0xFF2B2417), c + d * (f * 0.56f), c + d * (f * 0.94f), 3.2.dp.toPx(), StrokeCap.Round)
        if (lit) drawLine(Nx.Lamp, c + d * (f * 0.62f), c + d * (f * 0.90f), 1.4.dp.toPx(), StrokeCap.Round)
    }
}

private const val KNOB_SWEEP = 4.71239f
