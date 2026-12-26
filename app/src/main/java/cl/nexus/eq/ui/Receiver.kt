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
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

const val SPECTRUM_BANDS = 24

private val stars = Random(12).let { r -> List(70) { Triple(r.nextFloat(), r.nextFloat(), 0.4f + r.nextFloat()) } }

/** Interior de la nave: casco oscuro, malla hexagonal y una ventana de estrellas arriba. */
fun Modifier.hull(): Modifier = drawBehind {
    drawRect(Brush.verticalGradient(listOf(Color(0xFF0A0F16), Color(0xFF0B0E10), Color(0xFF111518))))
    for ((x, y, s) in stars) drawCircle(Color.White.copy(alpha = 0.10f + 0.25f * s * (1 - y)), s * 0.9.dp.toPx(), Offset(x * size.width, y * size.height * 0.5f))
    val r = 22.dp.toPx(); val w = r * 1.732f
    var row = 0; var y = size.height * 0.45f
    while (y < size.height + r) {
        var x = if (row % 2 == 0) 0f else w / 2
        val a = 0.05f * ((y - size.height * 0.45f) / (size.height * 0.55f)).coerceIn(0f, 1f)
        while (x < size.width + w) {
            val p = Path(); for (i in 0..5) { val t = PI / 3 * i + PI / 6; val px = x + r * cos(t).toFloat(); val py = y + r * sin(t).toFloat(); if (i == 0) p.moveTo(px, py) else p.lineTo(px, py) }
            p.close(); drawPath(p, Nx.Steel.copy(alpha = a), style = Stroke(1.dp.toPx())); x += w
        }
        y += r * 1.5f; row++
    }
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

/** Ventana de vidrio hundida en el aluminio. */
fun DrawScope.glassWindow(r: Rect, light: Float, tint: Color = Nx.Glow) {
    val c = CornerRadius(5.dp.toPx())
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF55524A), Color(0xFFF7F4EA)), r.top - 2.dp.toPx(), r.bottom + 2.dp.toPx()), r.topLeft - Offset(2.dp.toPx(), 2.dp.toPx()), Size(r.width + 4.dp.toPx(), r.height + 4.dp.toPx()), CornerRadius(7.dp.toPx()))
    drawRoundRect(Nx.Glass, r.topLeft, r.size, c)
    drawRoundRect(Brush.radialGradient(listOf(tint.copy(alpha = 0.16f * light), Color.Transparent), r.center, r.width * 0.6f), r.topLeft, r.size, c)
}

/** Analizador fluorescente: segmentos con retención de pico y rejilla tenue siempre visible, como en un display apagado. */
@Composable
fun FluoroSpectrum(st: ReceiverState, shape: FloatArray, power: () -> Float, modifier: Modifier) {
    Canvas(modifier) {
        st.sec
        val p = power(); val n = SPECTRUM_BANDS; val rows = 12
        val cw = size.width / n; val rh = size.height / rows; val live = st.bars.any { it > 0.03f }
        for (i in 0 until n) for (k in 0 until rows) {
            val u = (k + 1f) / rows
            // Sin música dibuja la curva del ecualizador, tenue: no finge espectro.
            val on = if (live) st.bars[i] >= u - 0.5f / rows else shape[i] >= u
            val c = if (k >= rows - 2) Nx.Alert else if (k >= rows - 4) Nx.Lamp else Nx.Glow
            val peak = live && (st.peaks[i] * rows).toInt() == k && st.peaks[i] > 0.05f
            val a = if (on) p * (if (live) 1f else 0.30f) else if (peak) p * 0.9f else 0.07f
            drawRect(c.copy(alpha = a.coerceAtLeast(0.07f)), Offset(i * cw + cw * 0.12f, size.height - (k + 1) * rh + rh * 0.2f), Size(cw * 0.76f, rh * 0.62f))
        }
        if (p > 0.05f) drawRect(Brush.verticalGradient(listOf(Color.Transparent, Nx.Glow.copy(alpha = 0.10f * p))), blendMode = BlendMode.Plus)
    }
}

/** Vúmetro de aguja con luz fría de fondo. */
@Composable
fun NeedleMeter(st: ReceiverState, high: Boolean, power: () -> Float, modifier: Modifier) {
    Canvas(modifier) {
        st.sec
        val p = power(); val v = (if (high) st.high else st.low).coerceIn(-0.03f, 1.06f)
        val r = Rect(2.dp.toPx(), 2.dp.toPx(), size.width - 2.dp.toPx(), size.height - 2.dp.toPx())
        glassWindow(r, 0f)
        val face = lerp(Color(0xFF1B2226), Color(0xFFBFE6F2), p)
        clipRect(r.left, r.top, r.right, r.bottom) {
            drawRoundRect(Brush.radialGradient(listOf(lerp(face, Color.White, 0.55f * p), face, lerp(Color(0xFF0C1012), Color(0xFF3F8FB0), p)), Offset(r.center.x, r.bottom), r.width * 0.85f), r.topLeft, r.size, CornerRadius(5.dp.toPx()))
            val piv = Offset(r.center.x, r.bottom + r.height * 0.42f); val rad = r.height * 1.16f
            fun ang(u: Float) = (-PI / 2 + (u - 0.5f) * 1.22f).toFloat()
            fun pt(u: Float, k: Float) = piv + Offset(rad * k * cos(ang(u)), rad * k * sin(ang(u)))
            val ink = lerp(Color(0xFF58646A), Color(0xFF14202A), p); val red = lerp(Color(0xFF5E3830), Color(0xFFD0321C), p)
            for ((a, b, c, w) in listOf(Q(0f, 0.74f, ink, 1.4f), Q(0.74f, 1f, red, 4f))) {
                val path = Path(); for (i in 0..16) { val q = pt(a + (b - a) * i / 16, 1f); if (i == 0) path.moveTo(q.x, q.y) else path.lineTo(q.x, q.y) }
                drawPath(path, c, style = Stroke(w.dp.toPx()))
            }
            for (i in 0..12) { val u = i / 12f; drawLine(if (u > 0.74f) red else ink, pt(u, 1f), pt(u, if (i % 3 == 0) 1.13f else 1.07f), (if (i % 3 == 0) 1.8f else 1f).dp.toPx()) }
            val tip = pt(v, 1.10f)
            drawLine(Color.Black.copy(alpha = 0.25f), piv + Offset(3.dp.toPx(), 3.dp.toPx()), tip + Offset(3.dp.toPx(), 3.dp.toPx()), 1.6.dp.toPx(), StrokeCap.Round)
            drawLine(lerp(Color(0xFF8C969A), Color(0xFF10181C), p), piv, tip, 1.6.dp.toPx(), StrokeCap.Round)
            drawCircle(Color(0xFF14181A), r.height * 0.13f, Offset(r.center.x, r.bottom + r.height * 0.02f))
            drawPath(Path().apply { moveTo(r.left, r.top); lineTo(r.left + r.width * 0.55f, r.top); lineTo(r.left + r.width * 0.25f, r.bottom); lineTo(r.left, r.bottom); close() }, Color.White.copy(alpha = 0.06f))
        }
    }
}

private data class Q(val a: Float, val b: Float, val c: Color, val w: Float)

/** Núcleo de energía: cristal suspendido entre abrazaderas blindadas. Late con los graves. */
@Composable
fun EnergyCore(st: ReceiverState, power: () -> Float, modifier: Modifier) {
    Canvas(modifier) {
        val t = st.sec / 1e9f % 3600f; val p = power(); val w = size.width; val h = size.height; val c = center
        glassWindow(Rect(2.dp.toPx(), 2.dp.toPx(), w - 2.dp.toPx(), h - 2.dp.toPx()), 0f)
        val beat = st.low.coerceIn(0f, 1f)
        val a = p * (0.55f + 0.45f * beat)
        drawCircle(Brush.radialGradient(listOf(Nx.Plasma.copy(alpha = 0.75f * a), Nx.Glow.copy(alpha = 0.22f * a), Color.Transparent), c, w * 0.62f), w * 0.62f, c)
        for (k in 0..1) rotate(if (k == 0) t * 38f else -t * 24f, c) {
            drawArc(Nx.Glow.copy(alpha = 0.15f + 0.65f * p), 0f, 110f, false, c - Offset(w * (.36f - k * .07f), w * (.36f - k * .07f)), Size(w * (.72f - k * .14f), w * (.72f - k * .14f)), style = Stroke(1.6.dp.toPx()))
            drawArc(Nx.Glow.copy(alpha = 0.15f + 0.65f * p), 180f, 70f, false, c - Offset(w * (.36f - k * .07f), w * (.36f - k * .07f)), Size(w * (.72f - k * .14f), w * (.72f - k * .14f)), style = Stroke(1.6.dp.toPx()))
        }
        // Cristal facetado girando sobre su eje.
        translate(0f, h * 0.018f * sin(t * 1.7f) * p) {
            val hh = h * (0.29f + 0.03f * beat * p); val rw = w * 0.17f; val n = 6
            val ring = List(n) { i -> val g = t * 0.9f + (2 * PI * i / n).toFloat(); Triple(c.x + rw * cos(g), c.y + rw * 0.28f * sin(g), sin(g)) }
            for (front in listOf(false, true)) for (i in 0 until n) {
                val m = ring[i]; val q = ring[(i + 1) % n]; val z = (m.third + q.third) / 2
                if ((z > 0) != front) continue
                val shade = (0.5f + 0.5f * z)
                val base = lerp(Color(0xFF263038), lerp(Nx.Plasma, Color(0xFFD9FFFB), shade * (0.55f + 0.45f * beat)), p)
                for (end in listOf(-1f, 1f)) drawPath(Path().apply { moveTo(m.first, m.second); lineTo(q.first, q.second); lineTo(c.x, c.y + end * hh); close() }, lerp(base, Color.Black, if (end > 0) 0.28f else 0f).copy(alpha = if (front) 0.92f else 0.5f))
            }
        }
        for (s in listOf(-1f, 1f)) { // abrazaderas
            val y = if (s < 0) 2.dp.toPx() else h - 2.dp.toPx()
            drawPath(Path().apply { moveTo(c.x - w * .30f, y); lineTo(c.x + w * .30f, y); lineTo(c.x + w * .14f, y - s * h * .115f); lineTo(c.x - w * .14f, y - s * h * .115f); close() }, Brush.verticalGradient(listOf(Color(0xFF8C979C), Color(0xFF2B3135)), minOf(y, y - s * h * .115f), maxOf(y, y - s * h * .115f)))
            drawLine(Nx.Lamp.copy(alpha = 0.25f + 0.75f * p), Offset(c.x - w * .10f, y - s * h * .085f), Offset(c.x + w * .10f, y - s * h * .085f), 2.dp.toPx())
        }
    }
}

/** Compuertas blindadas. [open] 0 = cerradas, 1 = abiertas. */
@Composable
fun BlastDoors(open: () -> Float, modifier: Modifier) {
    Canvas(modifier) {
        val o = open(); if (o >= 1f) return@Canvas
        val w = size.width; val h = size.height; val tooth = w * 0.10f
        for (top in listOf(true, false)) translate(0f, (h / 2 + tooth) * o * if (top) -1 else 1) {
            val m = h / 2
            val p = Path().apply {
                if (top) { moveTo(0f, 0f); lineTo(w, 0f) } else { moveTo(0f, h); lineTo(w, h) }
                lineTo(w, m - tooth / 2); lineTo(w * .72f, m - tooth / 2); lineTo(w * .62f, m + tooth / 2); lineTo(w * .38f, m + tooth / 2); lineTo(w * .28f, m - tooth / 2); lineTo(0f, m - tooth / 2); close()
            }
            drawPath(p, Brush.verticalGradient(if (top) listOf(Color(0xFF15191C), Color(0xFF3A4248)) else listOf(Color(0xFF343B40), Color(0xFF101315)), if (top) 0f else m, if (top) m else h))
            drawPath(p, Nx.Brushed); drawPath(p, Color(0xFF7B868C), style = Stroke(2.dp.toPx()))
            val band = if (top) m - tooth / 2 - 34.dp.toPx() else m + tooth / 2 + 16.dp.toPx()
            hazard(band, 16.dp.toPx())
            for (k in 1..3) { val y = if (top) band * k / 4 else band + 16.dp.toPx() + (h - band) * k / 4; drawLine(Color.Black.copy(alpha = 0.6f), Offset(0f, y), Offset(w, y), 3.dp.toPx()); drawLine(Color.White.copy(alpha = 0.08f), Offset(0f, y + 3.dp.toPx()), Offset(w, y + 3.dp.toPx()), 1.dp.toPx()); for (x in listOf(.08f, .5f, .92f)) hexBolt(Offset(w * x, y + 18.dp.toPx()), 6.dp.toPx()) }
        }
    }
}
