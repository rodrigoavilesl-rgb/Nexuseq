package cl.nexus.eq.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin

const val SPECTRUM_BANDS = 24

/** La pieza a oscuras alrededor del equipo, con la luz tibia que él mismo echa. */
fun Modifier.room(): Modifier = drawBehind {
    drawRect(Brush.verticalGradient(listOf(Color(0xFF17120E), Color(0xFF0D0A08))))
    drawCircle(Brush.radialGradient(listOf(Nx.Lamp.copy(alpha = 0.10f), Color.Transparent), Offset(size.width / 2, size.height * 0.3f), size.width), size.width, Offset(size.width / 2, size.height * 0.3f))
}

/** Estado físico del frente: agujas y barras con inercia propia. */
class ReceiverState {
    val bars = FloatArray(SPECTRUM_BANDS); val peaks = FloatArray(SPECTRUM_BANDS)
    var low = 0f; var high = 0f; private var vLow = 0f; private var vHigh = 0f
    var sec by mutableLongStateOf(0L)

    fun step(l: FloatArray, dt: Float, power: Float) {
        for (i in bars.indices) {
            val t = l[i] * power
            bars[i] += (t - bars[i]) * ((if (t > bars[i]) 24f else 7f) * dt).coerceAtMost(1f)
            peaks[i] = if (bars[i] > peaks[i]) bars[i] else (peaks[i] - 0.45f * dt).coerceAtLeast(0f)
        }
        // Aguja como masa con resorte: se pasa un poco y vuelve, igual que un VU de verdad.
        val a = l.slice(0..6).max() * power * 0.92f; val b = l.slice(13..23).max() * power * 0.92f
        val n = 4; repeat(n) { val h = dt / n; vLow += ((a - low) * 190f - vLow * 19f) * h; low += vLow * h; vHigh += ((b - high) * 190f - vHigh * 19f) * h; high += vHigh * h }
    }
}

@Composable
fun rememberReceiver(levels: () -> FloatArray, power: () -> Float, animate: Boolean): ReceiverState {
    val st = remember { ReceiverState() }
    val read by rememberUpdatedState(levels); val pw by rememberUpdatedState(power)
    LaunchedEffect(animate) {
        if (!animate) { repeat(60) { st.step(read(), 0.05f, pw()) }; st.sec = 1; return@LaunchedEffect }
        var last = 0L
        while (true) withFrameNanos { t ->
            if (t - last < 28_000_000L) return@withFrameNanos // ~30 cuadros/s
            st.step(read(), if (last == 0L) 0.016f else ((t - last) / 1e9f).coerceIn(0f, 0.1f), pw()); last = t; st.sec = t
        }
    }
    return st
}

/** Ventana de vidrio negro hundida en el aluminio. */
fun DrawScope.glassWindow(r: Rect) {
    val m = 2.dp.toPx()
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF6B5F47), Color(0xFFFFFAEE)), r.top - m, r.bottom + m), r.topLeft - Offset(m, m), Size(r.width + 2 * m, r.height + 2 * m), CornerRadius(5.dp.toPx()))
    drawRoundRect(Nx.Glass, r.topLeft, r.size, CornerRadius(4.dp.toPx()))
}

/** Vúmetro grande de aguja, esfera crema iluminada por dos ampolletas desde abajo. Escala relativa, 0 a 100. */
@Composable
fun NeedleMeter(st: ReceiverState, high: Boolean, label: String, power: () -> Float, modifier: Modifier) {
    val tm = rememberTextMeasurer()
    Canvas(modifier) {
        st.sec
        val p = power(); val v = (if (high) st.high else st.low).coerceIn(-0.03f, 1.05f)
        val r = Rect(0f, 0f, size.width, size.height); val cr = CornerRadius(3.dp.toPx())
        clipRect(r.left, r.top, r.right, r.bottom) {
            drawRoundRect(lerp(Color(0xFF2A241B), Color(0xFFF2D9A4), p), r.topLeft, r.size, cr)
            for (x in listOf(0.22f, 0.78f)) drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF6DC).copy(alpha = 0.95f * p), Color(0xFFFFC766).copy(alpha = 0.35f * p), Color.Transparent), Offset(r.width * x, r.height * 1.02f), r.width * 0.55f), r.width * 0.55f, Offset(r.width * x, r.height * 1.02f))
            drawRect(Brush.verticalGradient(listOf(Color(0x88502A08), Color.Transparent), 0f, r.height * 0.5f), alpha = 0.35f + 0.25f * (1 - p))
            val piv = Offset(r.center.x, r.height * 1.28f); val rad = r.height * 0.98f
            fun ang(u: Float) = (-PI / 2 + (u - 0.5f) * 1.42f).toFloat()
            fun pt(u: Float, k: Float) = piv + Offset(rad * k * cos(ang(u)), rad * k * sin(ang(u)))
            val ink = lerp(Color(0xFF6E624D), Color(0xFF2A1E10), p); val red = lerp(Color(0xFF6B3426), Color(0xFFC22A12), p)
            fun arc(a: Float, b: Float, c: Color, w: Float) { val path = Path(); for (i in 0..16) { val q = pt(a + (b - a) * i / 16, 1f); if (i == 0) path.moveTo(q.x, q.y) else path.lineTo(q.x, q.y) }; drawPath(path, c, style = Stroke(w.dp.toPx())) }
            arc(0f, 0.8f, ink, 1.2f); arc(0.8f, 1f, red, 3.4f)
            for (i in 0..20) { val u = i / 20f; val big = i % 4 == 0; drawLine(if (u > 0.79f) red else ink, pt(u, 1f), pt(u, if (big) 1.075f else 1.04f), (if (big) 1.6f else 0.9f).dp.toPx()) }
            for (i in 0..5) { val t = tm.measure("${i * 20}", TextStyle(color = if (i >= 4) red else ink, fontFamily = Nx.Panel, fontWeight = FontWeight.Bold, fontSize = 10.sp)); val q = pt(i / 5f, 1.155f); drawText(t, topLeft = Offset((q.x - t.size.width / 2f).coerceIn(1f, r.width - t.size.width - 1f), q.y - t.size.height / 2f)) }
            val t = tm.measure(label, TextStyle(color = ink, fontFamily = Nx.Panel, fontSize = 13.sp)); drawText(t, topLeft = Offset(r.center.x - t.size.width / 2f, r.height * 0.60f))
            val tip = pt(v, 1.06f); val sh = Offset(2.5.dp.toPx(), 3.dp.toPx())
            drawLine(Color.Black.copy(alpha = 0.22f), piv + sh, tip + sh, 1.6.dp.toPx(), StrokeCap.Round)
            drawLine(lerp(Color(0xFF17120C), Color(0xFF120C06), p), piv, tip, 1.5.dp.toPx(), StrokeCap.Round)
            drawPath(Path().apply { moveTo(0f, 0f); lineTo(r.width * 0.5f, 0f); lineTo(r.width * 0.2f, r.height); lineTo(0f, r.height); close() }, Color.White.copy(alpha = 0.07f))
        }
        drawRoundRect(Color(0xFF2A2116), r.topLeft, r.size, cr, style = Stroke(1.5.dp.toPx()))
    }
}

private val DIAL = listOf(60.0 to "60", 125.0 to "125", 250.0 to "250", 500.0 to "500", 1000.0 to "1k", 2000.0 to "2k", 4000.0 to "4k", 8000.0 to "8k")
private fun dialX(f: Double) = (ln(f / 45.0) / ln(15000.0 / 45.0)).toFloat()

/** Dial de sintonía: la escala es la frecuencia, las rayas finas son la música y el haz frío es tu ecualización. */
@Composable
fun TunerDial(st: ReceiverState, shape: FloatArray, power: () -> Float, modifier: Modifier) {
    val tm = rememberTextMeasurer(); val line = remember { Path() }
    Canvas(modifier) {
        st.sec
        val p = power(); val w = size.width; val top = size.height * 0.70f; val warm = Nx.Glow.copy(alpha = 0.25f + 0.75f * p)
        val n = SPECTRUM_BANDS * 3
        for (i in 0 until n) {
            val u = (i + 0.5f) / n; val b = (u * SPECTRUM_BANDS - 0.5f).coerceIn(0f, SPECTRUM_BANDS - 1f); val k = b.toInt().coerceAtMost(SPECTRUM_BANDS - 2); val v = st.bars[k] + (st.bars[k + 1] - st.bars[k]) * (b - k)
            if (v > 0.02f) drawLine(Brush.verticalGradient(listOf(Nx.Beam.copy(alpha = 0.55f * p), Nx.Beam.copy(alpha = 0.08f * p)), top * (1 - v), top), Offset(u * w, top * (1 - v)), Offset(u * w, top), 1.6.dp.toPx())
        }
        drawLine(warm, Offset(0f, top), Offset(w, top), 1.2.dp.toPx())
        var f = 50.0
        while (f < 15000) { val x = dialX(f) * w; drawLine(warm.copy(alpha = warm.alpha * 0.6f), Offset(x, top), Offset(x, top + 4.dp.toPx()), 1.dp.toPx()); f += when { f < 100 -> 10.0; f < 1000 -> 100.0; else -> 1000.0 } }
        for ((hz, s) in DIAL) { val x = dialX(hz) * w; drawLine(warm, Offset(x, top), Offset(x, top + 7.dp.toPx()), 1.4.dp.toPx()); val t = tm.measure(s, TextStyle(color = warm, fontFamily = Nx.Panel, fontSize = 12.sp)); drawText(t, topLeft = Offset((x - t.size.width / 2).coerceIn(0f, w - t.size.width), size.height - t.size.height)) }
        line.reset(); for (i in shape.indices) { val x = w * (i + 0.5f) / shape.size; val y = top * (1 - shape[i]).coerceIn(0.03f, 0.97f); if (i == 0) { line.moveTo(0f, y); line.lineTo(x, y) } else line.lineTo(x, y) }; line.lineTo(w, top * (1 - shape.last()).coerceIn(0.03f, 0.97f))
        val a = 0.12f + 0.88f * p
        drawPath(line, Nx.Beam.copy(alpha = 0.22f * p), style = Stroke(7.dp.toPx())); drawPath(line, Nx.Beam.copy(alpha = a), style = Stroke(1.8.dp.toPx()))
    }
}

/** Puertas de nogal del mueble. [open] 0 = cerradas, 1 = abiertas. */
@Composable
fun CabinetDoors(open: () -> Float, modifier: Modifier) {
    Canvas(modifier) {
        val o = open(); if (o >= 1f) return@Canvas
        val w = size.width; val h = size.height; val m = w / 2
        for (left in listOf(true, false)) translate(m * o * if (left) -1 else 1, 0f) {
            val at = Offset(if (left) 0f else m, 0f); val s = Size(m, h)
            drawRect(Nx.Walnut, at, s)
            drawRect(Brush.horizontalGradient(if (left) listOf(Color(0x55000000), Color(0x22FFFFFF), Color(0x66000000)) else listOf(Color(0x66000000), Color(0x22FFFFFF), Color(0x55000000)), at.x, at.x + m), at, s)
            val e = 16.dp.toPx(); drawRect(Color(0x66000000), at + Offset(e, e * 2.5f), Size(m - 2 * e, h - 5 * e), style = Stroke(3.dp.toPx())); drawRect(Color(0x33FFE2B0), at + Offset(e + 3.dp.toPx(), e * 2.5f + 3.dp.toPx()), Size(m - 2 * e, h - 5 * e), style = Stroke(1.dp.toPx()))
            val hx = if (left) m - 13.dp.toPx() else m + 7.dp.toPx(); drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFFAF1DD), Color(0xFF8E7F60)), hx, hx + 6.dp.toPx()), Offset(hx, h / 2 - 44.dp.toPx()), Size(6.dp.toPx(), 88.dp.toPx()), CornerRadius(3.dp.toPx()))
        }
        // La luz del equipo se cuela por la rendija.
        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Nx.Glow.copy(alpha = 0.7f * (1 - o)), Color.Transparent), m - 10.dp.toPx(), m + 10.dp.toPx()), Offset(m - 10.dp.toPx(), 0f), Size(20.dp.toPx(), h))
    }
}
