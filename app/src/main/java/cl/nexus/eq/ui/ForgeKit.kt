package cl.nexus.eq.ui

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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

fun fmt(v: Double) = (if (v > 0.04) "+" else if (v < -0.04) "−" else "") + "%.1f".format(kotlin.math.abs(v)).replace('.', ',')

@Composable
fun Say(text: String, color: Color = Nx.Bone, size: Int = 15, modifier: Modifier = Modifier, bold: Boolean = false, align: TextAlign? = null, lines: Int = Int.MAX_VALUE) =
    Text(text, modifier, color, size.sp, fontFamily = Nx.Body, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, lineHeight = (size * 1.28f).sp, textAlign = align, maxLines = lines, overflow = TextOverflow.Ellipsis)

/** Letra gótica dorada para nombres propios; nunca para instrucciones. */
@Composable
fun Gothic(text: String, size: Int, modifier: Modifier = Modifier, brush: Brush = Brush.verticalGradient(listOf(Color(0xFFFFF0C4), Nx.BrassHi, Nx.Brass)), lines: Int = 1) =
    Text(text, modifier, style = TextStyle(brush = brush, fontFamily = Nx.Gothic, fontWeight = FontWeight.SemiBold, fontSize = size.sp, lineHeight = size.sp), maxLines = lines, overflow = TextOverflow.Ellipsis)

@Composable
fun Carved(text: String, color: Color = Nx.BrassHi, size: Int = 13, modifier: Modifier = Modifier, align: TextAlign? = null) =
    Text(text, modifier, color, size.sp, fontFamily = Nx.Carved, fontWeight = FontWeight.Bold, textAlign = align, maxLines = 1, softWrap = false)

/** Placa de hierro con canto de bronce y remaches. */
fun Modifier.ironPlate(edge: Brush = Nx.BrassEdge): Modifier = this
    .clip(Nx.Cut)
    .background(Brush.verticalGradient(listOf(Nx.IronHi, Nx.Iron, Nx.IronLo)))
    .background(Nx.Grain)
    .border(1.dp, edge, Nx.Cut)
    .drawBehind {
        val m = 13.dp.toPx()
        for (p in listOf(Offset(m, m), Offset(size.width - m, m), Offset(m, size.height - m), Offset(size.width - m, size.height - m))) {
            drawCircle(Color.Black.copy(alpha = 0.6f), 3.dp.toPx(), p + Offset(1f, 1.5f))
            drawCircle(Nx.BrassLo, 2.6.dp.toPx(), p)
            drawCircle(Nx.BrassHi.copy(alpha = 0.7f), 1.dp.toPx(), p - Offset(1f, 1f))
        }
    }

@Composable
fun Plate(title: String?, modifier: Modifier = Modifier, note: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().ironPlate().padding(horizontal = 18.dp, vertical = 16.dp)) {
        if (title != null) {
            Gothic(title, 25)
            if (note != null) Say(note, Nx.Ash, 14, Modifier.padding(top = 2.dp))
            Spacer(Modifier.height(12.dp))
        }
        content()
    }
}

enum class Face { BRASS, IRON, WAX }

@Composable
fun ForgeButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, face: Face = Face.IRON) {
    val bg = when (face) { Face.BRASS -> Nx.BrassFace; Face.WAX -> Nx.WaxFace; Face.IRON -> Brush.verticalGradient(listOf(Nx.IronHi, Nx.IronLo)) }
    Box(
        modifier.defaultMinSize(minHeight = 48.dp).clip(Nx.CutSm).background(bg).background(Nx.Grain)
            .border(1.dp, if (face == Face.IRON) Nx.BrassEdge else Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.35f), Color.Black.copy(alpha = 0.4f))), Nx.CutSm)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Say(text, if (face == Face.BRASS) Nx.Void else Nx.Bone, 15, bold = true, align = TextAlign.Center) }
}

/** Opciones excluyentes, como palancas de una misma placa. */
@Composable
fun <T> Levers(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((v, label) in options) {
            val on = v == selected
            Box(
                Modifier.weight(1f).height(48.dp).clip(Nx.CutSm)
                    .background(if (on) Nx.BrassFace else Brush.verticalGradient(listOf(Nx.IronLo, Nx.Iron)))
                    .border(1.dp, if (on) Nx.BrassHi else Nx.BrassLo, Nx.CutSm)
                    .selectable(on, role = Role.RadioButton) { onSelect(v) },
                contentAlignment = Alignment.Center,
            ) { Say(label, if (on) Nx.Void else Nx.Bone, 14, bold = on, align = TextAlign.Center, lines = 1) }
        }
    }
}

/** Interruptor tipo sello de cera: encendido = lacre rojo estampado. */
@Composable
fun SealToggle(title: String, hint: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp).toggleable(on, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) { Say(title, bold = true, size = 16); Say(hint, Nx.Ash, 14) }
        Spacer(Modifier.width(12.dp))
        Canvas(Modifier.width(48.dp).height(48.dp)) {
            val c = center; val r = size.minDimension * 0.40f
            if (on) {
                drawCircle(Brush.radialGradient(listOf(Nx.Blood.copy(alpha = 0.55f), Color.Transparent), c, r * 1.6f), r * 1.6f, c)
                drawPath(blob(c, r), Brush.radialGradient(listOf(Color(0xFFD93B50), Nx.Blood, Color(0xFF5E0B17)), c - Offset(r * .3f, r * .4f), r * 1.7f))
                gear(c, r * 0.62f, 8, 0f, Color(0xFF5E0B17), 2.dp.toPx())
                drawCircle(Color(0xFFF08A98), r * 0.22f, c, style = Stroke(1.5.dp.toPx()))
            } else {
                drawCircle(Nx.IronLo, r, c); drawCircle(Nx.BrassLo, r, c, style = Stroke(1.5.dp.toPx()))
                gear(c, r * 0.62f, 8, 0f, Nx.BrassLo, 1.5.dp.toPx())
            }
        }
    }
}

private fun blob(c: Offset, r: Float) = Path().apply {
    val n = 48
    for (i in 0..n) {
        val a = 2 * PI * i / n
        val k = r * (1f + 0.055f * sin(5 * a + 1).toFloat() + 0.035f * sin(9 * a).toFloat())
        val p = Offset(c.x + k * cos(a).toFloat(), c.y + k * sin(a).toFloat())
        if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
    }
    close()
}

fun gearPath(c: Offset, r: Float, teeth: Int, angle: Float): Path = Path().apply {
    val step = 2 * PI / teeth
    for (i in 0 until teeth) {
        val a = angle + i * step
        for ((f, k) in listOf(0.0 to 0.80f, 0.22 to 0.80f, 0.30 to 1f, 0.70 to 1f, 0.78 to 0.80f)) {
            val x = c.x + r * k * cos(a + f * step).toFloat(); val y = c.y + r * k * sin(a + f * step).toFloat()
            if (i == 0 && f == 0.0) moveTo(x, y) else lineTo(x, y)
        }
    }
    close()
}

fun DrawScope.gear(c: Offset, r: Float, teeth: Int, angle: Float, color: Color, stroke: Float? = null) =
    if (stroke == null) drawPath(gearPath(c, r, teeth, angle), color) else drawPath(gearPath(c, r, teeth, angle), color, style = Stroke(stroke))

/** Deslizador con perilla de engranaje que gira al moverla. [origin] = valor desde donde se llena la ranura. */
@Composable
fun GearSlider(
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
            if (hint != null) Say(hint, Nx.Ash, 14, Modifier.padding(start = 8.dp).weight(1f), lines = 1) else Spacer(Modifier.weight(1f))
            Say(valueText, if (value == origin) Nx.Ash else Nx.Candle, 17, bold = true, lines = 1)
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
            drawRoundRect(Nx.BrassLo, Offset(pad - h, y - h / 2), Size(w + 2 * h, h), CornerRadius(h / 2), style = Stroke(1.dp.toPx()))
            for (i in 0..12) { val tx = pad + w * i / 12; drawLine(Nx.BrassLo, Offset(tx, y + h * 1.3f), Offset(tx, y + h * if (i % 3 == 0) 2.1f else 1.7f), 1.dp.toPx()) }
            val a = x(origin.coerceIn(range)); val b = x(value)
            if (a != b) drawRoundRect(Brush.horizontalGradient(if (b > a) listOf(Nx.Blood, Nx.Ember, Nx.Candle) else listOf(Nx.GlassBlue, Nx.GlassViolet), minOf(a, b), maxOf(a, b)), Offset(minOf(a, b), y - h / 4), Size(kotlin.math.abs(b - a), h / 2), CornerRadius(h / 4))
            val c = Offset(b, y); val r = 15.dp.toPx(); val ang = (b - pad) / r
            drawCircle(Color.Black.copy(alpha = 0.55f), r * 1.05f, c + Offset(0f, 2.5f.dp.toPx()))
            drawPath(gearPath(c, r, 10, ang), Brush.linearGradient(listOf(Nx.BrassHi, Nx.Brass, Nx.BrassLo), c - Offset(r, r), c + Offset(r, r)))
            drawCircle(Nx.IronLo, r * 0.46f, c)
            drawCircle(if (value == origin) Nx.BrassLo else Nx.Ember, r * 0.24f, c)
        }
    }
}

/** Miniatura grabada de la curva de un preset. */
@Composable
fun CurveEtch(resp: DoubleArray, on: Boolean, modifier: Modifier) {
    val line = remember(resp) { Path() }
    Canvas(modifier) {
        val range = 9.0
        fun y(db: Double) = (size.height / 2 - (db.coerceIn(-range, range) / range) * (size.height / 2 - 2)).toFloat()
        drawLine(Nx.BrassLo.copy(alpha = 0.6f), Offset(0f, y(0.0)), Offset(size.width, y(0.0)), 1f)
        line.reset()
        resp.forEachIndexed { i, d -> val x = size.width * i / (resp.size - 1); if (i == 0) line.moveTo(x, y(d)) else line.lineTo(x, y(d)) }
        if (on) drawPath(line, Nx.Ember.copy(alpha = 0.35f), style = Stroke(6.dp.toPx()))
        drawPath(line, if (on) Nx.Candle else Nx.Brass, style = Stroke(2.dp.toPx()))
    }
}
