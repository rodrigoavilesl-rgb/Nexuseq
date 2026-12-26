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
import androidx.compose.ui.graphics.drawscope.clipRect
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

/** Rótulo ancho serigrafiado, como el nombre de un equipo en su frente. */
@Composable
fun Title(text: String, size: Int, modifier: Modifier = Modifier, color: Color = Nx.SteelHi, lines: Int = 1) =
    Text(text, modifier, color, size.sp, fontFamily = Nx.Panel, maxLines = lines, overflow = TextOverflow.Ellipsis, lineHeight = (size * 1.2f).sp)

@Composable
fun Engraved(text: String, color: Color = Nx.SteelHi, size: Int = 13, modifier: Modifier = Modifier, align: TextAlign? = null) =
    Text(text, modifier, color, size.sp, fontFamily = Nx.Panel, textAlign = align, maxLines = 1, softWrap = false)

/** Letra de matriz de puntos de un display fluorescente. */
@Composable
fun Matrix(text: String, size: Int, modifier: Modifier = Modifier, color: Color = Nx.Glow, align: TextAlign? = null) =
    Text(text, modifier, style = TextStyle(color = color, fontFamily = Nx.Matrix, fontWeight = FontWeight.Black, fontSize = size.sp, lineHeight = size.sp, shadow = Shadow(color.copy(alpha = 0.75f), Offset.Zero, 14f)), textAlign = align, maxLines = 1, overflow = TextOverflow.Ellipsis)

fun DrawScope.hexBolt(c: Offset, r: Float, light: Boolean = false) {
    drawCircle(Color.Black.copy(alpha = 0.45f), r * 1.18f, c + Offset(0f, r * 0.18f))
    drawCircle(if (light) Nx.SteelFace else Brush.verticalGradient(listOf(Color(0xFF7C878D), Color(0xFF2E3438)), c.y - r, c.y + r), r, c)
    val h = Path(); for (i in 0..5) { val a = Math.PI / 3 * i + 0.3; val x = c.x + r * 0.55f * cos(a).toFloat(); val y = c.y + r * 0.55f * sin(a).toFloat(); if (i == 0) h.moveTo(x, y) else h.lineTo(x, y) }
    h.close(); drawPath(h, Color(0xFF14181A))
}

/** Franjas de advertencia de maquinaria pesada. */
fun DrawScope.hazard(top: Float, h: Float, left: Float = 0f, right: Float = size.width, color: Color = Nx.Lamp, unit: Float = h) = clipRect(left, top, right, top + h) {
    drawRect(Color(0xFF14171A), Offset(left, top), Size(right - left, h))
    var x = left - h - unit
    while (x < right + h) { drawPath(Path().apply { moveTo(x, top + h); lineTo(x + h, top); lineTo(x + h + unit, top); lineTo(x + unit, top + h); close() }, color.copy(alpha = 0.85f)); x += unit * 2.2f }
}

/** Plancha de casco con dos esquinas cortadas y pernos en las rectas. */
fun Modifier.hullPlate(): Modifier = this
    .clip(Nx.Cut)
    .background(Brush.verticalGradient(listOf(Nx.HullHi, Nx.Hull, Nx.HullLo)))
    .background(Nx.Brushed)
    .border(1.dp, Nx.SteelEdge, Nx.Cut)
    .drawBehind { val m = 10.dp.toPx(); val r = 3.2.dp.toPx(); hexBolt(Offset(size.width - m, m), r); hexBolt(Offset(m, size.height - m), r) }

@Composable
fun Plate(title: String?, modifier: Modifier = Modifier, note: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().hullPlate().padding(horizontal = 18.dp, vertical = 16.dp)) {
        if (title != null) {
            Title(title, 18)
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
            .border(1.dp, if (lit) Nx.Glow.copy(alpha = 0.8f) else Color(0xFF565F64), Nx.CutSm)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Say(text, if (lit) Color.White else Nx.Ink, 16, bold = true, align = TextAlign.Center) }
}

/** Teclera de selección: la elegida queda hundida y con su luz encendida. */
@Composable
fun <T> KeyRow(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(Nx.CutSm).background(Color(0xFF0B0D0F)).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for ((v, label) in options) {
            val on = v == selected
            Column(
                Modifier.weight(1f).height(48.dp).clip(Nx.CutSm)
                    .background(if (on) Brush.verticalGradient(listOf(Color(0xFF6D767B), Color(0xFFA3ABAF))) else Nx.SteelFace).background(Nx.Brushed)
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
    nut.close(); drawPath(nut, Nx.SteelFace); drawPath(nut, Color(0xFF596267), style = Stroke(1.dp.toPx()))
    drawCircle(Color(0xFF16191B), r * 0.52f, c)
    val dy = r * 1.25f * (1 - 2 * u); val tip = c + Offset(0f, dy)
    drawLine(Color(0xFF5E676C), c, tip, r * 0.62f, StrokeCap.Round)
    drawLine(Color(0xFFDDE2E3), c - Offset(r * 0.10f, 0f), tip - Offset(r * 0.10f, 0f), r * 0.30f, StrokeCap.Round)
    drawCircle(Brush.radialGradient(listOf(Color.White, Color(0xFFAEB6BA), Color(0xFF6A7479)), tip - Offset(r * .15f, r * .2f), r * 0.75f), r * 0.50f, tip)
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
            drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF7E888D), Color(0xFFF2F4F3), Color(0xFFC3C9CB), Color(0xFF6A7378)), o.x, o.x + cw), o, Size(cw, ch), CornerRadius(3.dp.toPx()))
            drawRect(if (value == origin) Nx.Ink else Nx.Lamp, Offset(b - 1.2.dp.toPx(), o.y + 3.dp.toPx()), Size(2.4.dp.toPx(), ch - 6.dp.toPx()))
        }
    }
}

/** Curva de un preset, como traza de osciloscopio. */
@Composable
fun CurveTrace(resp: DoubleArray, on: Boolean, modifier: Modifier) {
    val line = remember(resp) { Path() }
    Canvas(modifier) {
        val range = 9.0
        fun y(db: Double) = (size.height / 2 - (db.coerceIn(-range, range) / range) * (size.height / 2 - 2)).toFloat()
        drawLine(Nx.SteelLo.copy(alpha = 0.6f), Offset(0f, y(0.0)), Offset(size.width, y(0.0)), 1f)
        line.reset()
        resp.forEachIndexed { i, d -> val x = size.width * i / (resp.size - 1); if (i == 0) line.moveTo(x, y(d)) else line.lineTo(x, y(d)) }
        if (on) drawPath(line, Nx.Glow.copy(alpha = 0.30f), style = Stroke(6.dp.toPx()))
        drawPath(line, if (on) Nx.Glow else Nx.Steel, style = Stroke(2.dp.toPx()))
    }
}
