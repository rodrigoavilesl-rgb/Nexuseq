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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Arco apuntado inscrito en [r]. */
fun archPath(r: Rect, spring: Float = 0.42f): Path = Path().apply {
    val sy = r.top + r.height * spring
    moveTo(r.left, r.bottom); lineTo(r.left, sy)
    cubicTo(r.left, sy - (sy - r.top) * 0.55f, r.left + r.width * 0.24f, r.top + (sy - r.top) * 0.20f, r.center.x, r.top)
    cubicTo(r.right - r.width * 0.24f, r.top + (sy - r.top) * 0.20f, r.right, sy - (sy - r.top) * 0.55f, r.right, sy)
    lineTo(r.right, r.bottom); close()
}

/** Penumbra de piedra con brasas al pie: fondo fijo de toda la app. */
fun Modifier.crypt(): Modifier = drawBehind {
    drawRect(Brush.verticalGradient(listOf(Color(0xFF131018), Nx.Void, Color(0xFF120A08))))
    // Nervaduras de bóveda, apenas visibles.
    for (i in -3..3) {
        val x = size.width * (0.5f + i * 0.17f)
        drawLine(Color.White.copy(alpha = 0.022f), Offset(size.width / 2, -size.height * 0.05f), Offset(x + i * size.width * 0.12f, size.height), 10f)
    }
    drawRect(Brush.radialGradient(listOf(Nx.Ember.copy(alpha = 0.16f), Color.Transparent), Offset(size.width / 2, size.height * 1.05f), size.width))
    drawRect(Nx.Grain)
}

const val SPECTRUM_BANDS = 24

private class Dust(r: Random) {
    val x = r.nextFloat(); val phase = r.nextFloat(); val speed = 0.03f + r.nextFloat() * 0.07f
    val sway = 0.01f + r.nextFloat() * 0.03f; val size = 0.7f + r.nextFloat() * 1.6f
}

/**
 * Fachada de la nave: rosetón de vitral y tubos de órgano movidos por el espectro real.
 * Sin espectro (permiso no dado o silencio) queda en reposo y dibuja la curva del ecualizador: no finge música.
 */
@Composable
fun CathedralFacade(levels: () -> FloatArray, eqShape: FloatArray, animate: Boolean, modifier: Modifier) {
    val read by rememberUpdatedState(levels)
    val smooth = remember { FloatArray(SPECTRUM_BANDS) }
    val dust = remember { Random(3).let { r -> List(38) { Dust(r) } } }
    var now by remember { mutableLongStateOf(0L) }
    LaunchedEffect(animate) {
        if (!animate) { read().copyInto(smooth, 0, 0, SPECTRUM_BANDS); return@LaunchedEffect }
        var last = 0L
        while (true) withFrameNanos { t ->
            if (t - last < 28_000_000L) return@withFrameNanos // ~30 cuadros/s: fluido y cuida la batería
            val dt = if (last == 0L) 0.016f else ((t - last) / 1e9f).coerceIn(0f, 0.1f)
            last = t
            val l = read()
            for (i in smooth.indices) {
                val k = if (l[i] > smooth[i]) 22f else 5f
                smooth[i] += (l[i] - smooth[i]) * (k * dt).coerceAtMost(1f)
            }
            now = t
        }
    }
    Canvas(modifier) {
        val sec = now / 1e9f
        val live = smooth.any { it > 0.03f }
        val low = (smooth[0] + smooth[1] + smooth[2] + smooth[3]) / 4
        val all = smooth.sum() / smooth.size
        facade(smooth, eqShape, live, low, all, sec, dust)
    }
}

private fun DrawScope.facade(s: FloatArray, shape: FloatArray, live: Boolean, low: Float, all: Float, t: Float, dust: List<Dust>) {
    val w = size.width; val h = size.height
    val flicker = 0.86f + 0.09f * sin(t * 7.3f) * sin(t * 2.9f) + 0.05f * sin(t * 13f)
    val base = h * 0.965f

    // Resplandor del reactor tras el altar.
    drawRect(Brush.radialGradient(listOf(Nx.Ember.copy(alpha = (0.20f + 0.45f * low) * flicker), Color.Transparent), Offset(w / 2, h * 0.92f), w * (0.55f + 0.18f * low)))

    // Tubos del órgano: graves al centro, agudos hacia afuera, en espejo.
    val aw = w * 0.52f
    val side = (w - aw) / 2
    val n = SPECTRUM_BANDS / 2
    val pw = side / n
    for (i in 0 until n) {
        val v = if (live) (s[2 * i] + s[2 * i + 1]) / 2 else ((shape[2 * i] + shape[2 * i + 1]) / 2 * 0.5f + 0.28f)
        val restTop = h * (0.36f + 0.030f * i)
        val lift = h * 0.20f * (v - 0.25f)
        for (m in 0..1) {
            val x = if (m == 0) side - (i + 1) * pw else side + aw + i * pw
            pipe(x + pw * 0.07f, restTop - lift, pw * 0.86f, base, if (live) v else v * 0.45f, flicker)
        }
    }

    // Portal.
    val portal = Rect(w / 2 - aw / 2, h * 0.02f, w / 2 + aw / 2, base)
    drawPath(archPath(portal), Brush.verticalGradient(listOf(Color(0xFF3A3540), Color(0xFF1C1920), Color(0xFF0D0B0F))))
    drawPath(archPath(portal), Nx.BrassEdge, style = Stroke(3.dp.toPx()))
    val inner = Rect(portal.left + 9.dp.toPx(), portal.top + 15.dp.toPx(), portal.right - 9.dp.toPx(), base)
    val innerPath = archPath(inner)
    drawPath(innerPath, Color(0xFF070509))
    drawPath(innerPath, Nx.BrassLo, style = Stroke(1.5.dp.toPx()))

    val rc = Offset(w / 2, h * 0.36f); val rr = aw * 0.40f
    clipPath(innerPath) {
        // Luz que baja del vitral.
        for (k in 0 until 5) {
            val a = (k - 2) * 0.20f
            val c = GLASS[(k * 2) % GLASS.size]
            val p = Path().apply {
                moveTo(rc.x - rr * 0.25f, rc.y); lineTo(rc.x + rr * 0.25f, rc.y)
                lineTo(rc.x + a * h * 0.9f + rr * 0.5f, base); lineTo(rc.x + a * h * 0.9f - rr * 0.1f, base); close()
            }
            drawPath(p, Brush.verticalGradient(listOf(c.copy(alpha = 0.10f + 0.32f * all), Color.Transparent), rc.y, base), blendMode = BlendMode.Plus)
        }
        // Lancetas inferiores.
        val lw = inner.width / 5.4f
        for (k in 0 until 5) {
            val x = inner.center.x + (k - 2) * lw * 1.06f
            val v = if (live) s[4 + k * 4] else 0.12f
            val r = Rect(x - lw * 0.42f, h * 0.655f + kotlin.math.abs(k - 2) * h * 0.022f, x + lw * 0.42f, base + 4f)
            val ap = archPath(r, 0.30f)
            drawPath(ap, Brush.verticalGradient(listOf(lerp(Color(0xFF241019), Nx.Candle, v * flicker), lerp(Color(0xFF1A0A0C), Nx.Ember, 0.25f + v * 0.7f), Nx.Blood.copy(alpha = 0.55f)), r.top, r.bottom))
            drawPath(ap, Color(0xFF050406), style = Stroke(3.dp.toPx())); drawPath(ap, Nx.Brass.copy(alpha = 0.6f), style = Stroke(1.dp.toPx()))
        }
    }
    rose(rc, rr, s, shape, live, low, t, flicker)

    // Escalón y velas.
    drawRect(Brush.verticalGradient(listOf(Color(0xFF2B2730), Nx.IronLo), base, h), Offset(0f, base), Size(w, h - base))
    drawLine(Nx.Brass, Offset(0f, base), Offset(w, base), 1.5.dp.toPx())
    for ((i, fx) in listOf(0.035f, 0.085f, 0.135f, 0.865f, 0.915f, 0.965f).withIndex()) candle(Offset(w * fx, base), h * (0.050f + 0.018f * (i % 3)), t + i * 1.7f)

    // Ceniza encendida que sube con la energía.
    for (d in dust) {
        val y = 1f - ((t * d.speed * (1f + 1.2f * all) + d.phase) % 1f)
        val x = d.x + d.sway * sin(t * 0.8f + d.phase * 6.28f)
        val a = (y * (1 - y) * 4).coerceIn(0f, 1f) * (0.25f + 0.6f * all)
        drawCircle(Nx.Candle.copy(alpha = a), d.size.dp.toPx() * 0.7f, Offset(x * w, y * h))
    }
}

private val GLASS = listOf(Nx.Blood, Nx.GlassBlue, Nx.Candle, Nx.GlassGreen, Nx.GlassViolet, Nx.Ember)

private fun DrawScope.pipe(x: Float, top: Float, pw: Float, base: Float, v: Float, flicker: Float) {
    val mouth = base - (base - top) * 0.22f
    val body = Path().apply {
        moveTo(x, top + pw * 0.35f); quadraticTo(x + pw / 2, top - pw * 0.25f, x + pw, top + pw * 0.35f)
        lineTo(x + pw, mouth); lineTo(x + pw * 0.66f, base); lineTo(x + pw * 0.34f, base); lineTo(x, mouth); close()
    }
    drawPath(body, Brush.horizontalGradient(listOf(Color(0xFF2A2018), Nx.Brass, Color(0xFFD9BD78), Nx.BrassLo, Color(0xFF1C140C)), x, x + pw))
    drawPath(body, Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)), top, base))
    val g = (0.12f + v) * flicker
    drawOval(Nx.Ember.copy(alpha = (g * 0.55f).coerceIn(0f, 0.6f)), Offset(x - pw * 0.25f, mouth - pw * 1.1f), Size(pw * 1.5f, pw * 2.0f))
    drawOval(lerp(Color(0xFF2A0D06), Nx.Candle, g.coerceIn(0f, 1f)), Offset(x + pw * 0.2f, mouth - pw * 0.42f), Size(pw * 0.6f, pw * 0.62f))
}

private fun DrawScope.rose(c: Offset, r: Float, s: FloatArray, shape: FloatArray, live: Boolean, low: Float, t: Float, flicker: Float) {
    drawCircle(Brush.radialGradient(listOf(Nx.Candle.copy(alpha = 0.14f + 0.35f * low), Color.Transparent), c, r * 1.7f), r * 1.7f, c)
    rotate(t * 2.2f % 360f, c) { gear(c, r * 1.13f, 36, 0f, Color(0xFF120F14)); gear(c, r * 1.13f, 36, 0f, Nx.Brass, 1.5.dp.toPx()) }
    drawCircle(Color(0xFF0A080C), r, c)
    drawCircle(Nx.BrassEdge, r, c, style = Stroke(2.5.dp.toPx()))
    val n = SPECTRUM_BANDS
    val lead = Color(0xFF0A080C)
    for (i in 0 until n) {
        // Bandas alternadas a ambos lados: el rosetón late simétrico desde abajo (graves) hacia arriba (agudos).
        val k = if (i % 2 == 0) i / 2 else n - 1 - i / 2
        val a0 = (PI / 2 + 2 * PI * (k - 0.5) / n).toFloat()
        val v = if (live) s[i] else (shape[i] * 0.55f + 0.10f)
        val glass = GLASS[(i / 2) % GLASS.size]
        val lit = (0.16f + 0.95f * v) * flicker
        val r1 = r * (0.44f + 0.50f * v.coerceIn(0f, 1f))
        petal(c, r * 0.34f, r * 0.95f, a0, n, lerp(Color(0xFF0B090D), glass, 0.30f))
        petal(c, r * 0.34f, r1, a0, n, lerp(lerp(Color(0xFF16101A), glass, lit.coerceIn(0f, 1f)), Color(0xFFFFF3D6), ((v - 0.7f) * 0.7f).coerceIn(0f, 0.22f)))
        val b = a0 - (PI / n).toFloat()
        drawLine(lead, c + polar(r * 0.32f, b), c + polar(r * 0.97f, b), 2.2.dp.toPx())
    }
    for (k in listOf(0.34f, 0.66f, 0.96f)) drawCircle(lead, r * k, c, style = Stroke(2.2.dp.toPx()))
    // Corazón: reactor que late con los graves.
    val pr = r * (0.20f + 0.09f * low)
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF6DC), Nx.Candle, Nx.Ember, Nx.Blood), c, max(pr, 1f)), pr, c)
    rotate(-t * 9f % 360f, c) { gear(c, r * 0.31f, 12, 0f, Nx.BrassHi, 2.dp.toPx()) }
}

private fun polar(r: Float, a: Float) = Offset(r * cos(a), r * sin(a))

private fun DrawScope.petal(c: Offset, r0: Float, r1: Float, a: Float, n: Int, color: Color) {
    val d = (PI / n * 0.94).toFloat()
    val p0 = c + polar(r0, a - d); val p1 = c + polar(r1 * 0.90f, a - d); val tip = c + polar(r1, a); val p2 = c + polar(r1 * 0.90f, a + d); val p3 = c + polar(r0, a + d)
    drawPath(Path().apply { moveTo(p0.x, p0.y); lineTo(p1.x, p1.y); quadraticTo(tip.x, tip.y, p2.x, p2.y); lineTo(p3.x, p3.y); close() }, color)
}

private fun DrawScope.candle(foot: Offset, h: Float, t: Float) {
    val w = h * 0.30f
    drawRect(Brush.horizontalGradient(listOf(Color(0xFF8E7F63), Nx.Bone, Color(0xFF7B6C52)), foot.x - w / 2, foot.x + w / 2), Offset(foot.x - w / 2, foot.y - h), Size(w, h))
    val f = 1f + 0.16f * sin(t * 9f) * sin(t * 3.7f)
    val c = Offset(foot.x, foot.y - h - w * 0.9f)
    drawCircle(Brush.radialGradient(listOf(Nx.Candle.copy(alpha = 0.45f), Color.Transparent), c, w * 4.2f * f), w * 4.2f * f, c)
    drawPath(Path().apply { moveTo(c.x + w * 0.1f * sin(t * 5f), c.y - w * 1.1f * f); quadraticTo(c.x + w * 0.62f, c.y + w * 0.3f, c.x, c.y + w * 0.7f); quadraticTo(c.x - w * 0.62f, c.y + w * 0.3f, c.x + w * 0.1f * sin(t * 5f), c.y - w * 1.1f * f); close() }, Brush.verticalGradient(listOf(Nx.Candle, Color(0xFFFFF6DC), Nx.Ember), c.y - w, c.y + w))
}

/** Puertas de hierro que se abren al entrar. [open] 0 = cerradas, 1 = abiertas. */
@Composable
fun IronGates(open: () -> Float, modifier: Modifier) {
    Canvas(modifier) {
        val o = open()
        if (o >= 1f) return@Canvas
        val w = size.width; val h = size.height; val shift = w / 2 * o
        for (side in 0..1) {
            val x = if (side == 0) -shift else w / 2 + shift
            val hw = w / 2
            drawRect(Brush.horizontalGradient(listOf(Color(0xFF0D0B0F), Color(0xFF2A2630), Color(0xFF141117)), x, x + hw), Offset(x, 0f), Size(hw, h))
            drawRect(Nx.Grain, Offset(x, 0f), Size(hw, h))
            for (r in 0 until 3) {
                val rect = Rect(x + hw * 0.16f, h * (0.05f + r * 0.32f), x + hw * 0.84f, h * (0.32f + r * 0.32f))
                drawPath(archPath(rect), Color.Black.copy(alpha = 0.45f)); drawPath(archPath(rect), Nx.BrassEdge, style = Stroke(2.dp.toPx()))
            }
            val ex = if (side == 0) x + hw else x
            drawLine(Nx.Brass, Offset(ex, 0f), Offset(ex, h), 3.dp.toPx())
        }
        val c = Offset(w / 2, h / 2); val r = w * 0.23f
        for (side in 0..1) {
            val dx = if (side == 0) -shift else shift
            val clip = Path().apply { addRect(if (side == 0) Rect(0f, 0f, w / 2, h) else Rect(w / 2, 0f, w, h)) }
            drawContext.canvas.save(); drawContext.transform.translate(dx, 0f)
            clipPath(clip) {
                rotate(-90f * (o * 1.6f).coerceAtMost(1f), c) { gear(c, r, 16, 0f, Color(0xFF17131A)); gear(c, r, 16, 0f, Nx.Brass, 3.dp.toPx()) }
                drawCircle(Nx.BrassEdge, r * 0.62f, c, style = Stroke(2.dp.toPx()))
                val a = Rect(c.x - r * 0.34f, c.y - r * 0.50f, c.x + r * 0.34f, c.y + r * 0.44f)
                drawPath(archPath(a), Brush.verticalGradient(listOf(Nx.Candle, Nx.Ember, Nx.Blood), a.top, a.bottom))
            }
            drawContext.canvas.restore()
        }
    }
}
