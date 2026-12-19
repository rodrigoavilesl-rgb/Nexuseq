package cl.nexus.eq.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Fondo: acero casi negro con cuadrícula técnica y brasas al pie. */
fun Modifier.metalBackground(): Modifier = drawBehind {
    drawRect(Nx.Bg)
    val step = 28.dp.toPx()
    var x = 0f
    while (x < size.width) { drawLine(Color.White.copy(alpha = 0.03f), Offset(x, 0f), Offset(x, size.height), 1f); x += step }
    var y = 0f
    while (y < size.height) { drawLine(Color.White.copy(alpha = 0.03f), Offset(0f, y), Offset(size.width, y), 1f); y += step }
    drawRect(Brush.radialGradient(listOf(Nx.Orange.copy(alpha = 0.22f), Color.Transparent), Offset(size.width / 2, size.height + 40f), size.width * 1.1f))
    drawRect(Brush.radialGradient(listOf(Nx.Red.copy(alpha = 0.10f), Color.Transparent), Offset(0f, 0f), size.width * 0.9f))
}

/** Panel de acero con remaches en las esquinas y título con barra de fuego. */
@Composable
fun Panel(title: String?, modifier: Modifier = Modifier, right: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth()
            .clip(Nx.Shape)
            .background(Brush.verticalGradient(listOf(Nx.PanelTop, Nx.PanelBottom)))
            .border(1.dp, Nx.Steel, Nx.Shape)
            .drawBehind {
                val m = 7.dp.toPx()
                for (p in listOf(Offset(m, m), Offset(size.width - m, m), Offset(m, size.height - m), Offset(size.width - m, size.height - m))) {
                    drawCircle(Nx.SteelLo, 3.2.dp.toPx(), p)
                    drawCircle(Nx.SteelHi.copy(alpha = 0.8f), 1.4.dp.toPx(), p - Offset(0.8f, 0.8f))
                }
            }
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        if (title != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(3.dp).height(13.dp).background(Nx.FireV))
                Spacer(Modifier.width(8.dp))
                Text(title, color = Nx.Muted, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium, letterSpacing = 1.5.sp, modifier = Modifier.weight(1f))
                right?.invoke()
            }
            Spacer(Modifier.height(10.dp))
        }
        content()
    }
}

/** LED con halo. */
@Composable
fun Led(color: Color, on: Boolean = true, size: Dp = 10.dp) {
    Canvas(Modifier.size(size * 2)) {
        val c = Offset(this.size.width / 2, this.size.height / 2)
        if (on) drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.55f), Color.Transparent), c, this.size.width / 2), this.size.width / 2, c)
        drawCircle(if (on) color else Nx.SteelLo, size.toPx() / 2, c)
        if (on) drawCircle(Color.White.copy(alpha = 0.6f), size.toPx() / 6, c - Offset(size.toPx() / 6, size.toPx() / 6))
    }
}

/** Llama estilizada: capa de fuego y núcleo amarillo. */
@Composable
fun FlameLogo(size: Dp = 30.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        fun flame() = Path().apply {
            moveTo(0.55f * w, 0f)
            cubicTo(0.60f * w, 0.25f * h, 0.95f * w, 0.40f * h, 0.85f * w, 0.72f * h)
            cubicTo(0.78f * w, 0.95f * h, 0.62f * w, h, 0.50f * w, h)
            cubicTo(0.20f * w, h, 0.05f * w, 0.80f * h, 0.15f * w, 0.55f * h)
            cubicTo(0.20f * w, 0.42f * h, 0.30f * w, 0.38f * h, 0.33f * w, 0.20f * h)
            cubicTo(0.45f * w, 0.30f * h, 0.50f * w, 0.20f * h, 0.55f * w, 0f)
            close()
        }
        drawCircle(Brush.radialGradient(listOf(Nx.Orange.copy(alpha = 0.35f), Color.Transparent), Offset(w / 2, h * 0.7f), w), w, Offset(w / 2, h * 0.7f))
        drawPath(flame(), Brush.verticalGradient(listOf(Nx.Yellow, Nx.Orange, Nx.Red)))
        scale(0.5f, 0.5f, pivot = Offset(w / 2, h)) { drawPath(flame(), Brush.verticalGradient(listOf(Color(0xFFFFF3B0), Nx.Yellow))) }
    }
}

@Composable
fun FireText(text: String, size: Int, weight: FontWeight = FontWeight.Black, mono: Boolean = false) {
    Text(text, style = TextStyle(brush = Nx.Fire, fontSize = size.sp, fontWeight = weight, fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default))
}

@Composable
fun MetalText(text: String, size: Int, weight: FontWeight = FontWeight.Black) {
    Text(text, style = TextStyle(brush = Nx.Metal, fontSize = size.sp, fontWeight = weight))
}

/** Botón metálico: primario con fuego, secundario con acero. */
@Composable
fun MetalButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = false, accent: Color = Nx.Text) {
    Box(
        modifier
            .clip(Nx.Shape)
            .background(if (primary) Nx.Fire else Brush.verticalGradient(listOf(Nx.PanelTop, Nx.PanelBottom)))
            .border(1.dp, if (primary) Brush.linearGradient(listOf(Nx.Yellow, Nx.Red)) else Nx.Steel, Nx.Shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (primary) Color.White else accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, letterSpacing = 1.sp)
    }
}

@Composable
fun Chip(text: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(Nx.Shape)
            .background(if (on) Nx.Fire else Brush.verticalGradient(listOf(Nx.PanelTop, Nx.PanelBottom)))
            .border(1.dp, if (on) Brush.linearGradient(listOf(Nx.Yellow, Nx.Red)) else Nx.Steel, Nx.Shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) { Text(text, color = if (on) Color.White else Nx.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
}

/** Medidor LED de 24 segmentos: calypso → amarillo → rojo. */
@Composable
fun SegmentMeter(dbfs: Double, modifier: Modifier = Modifier, segments: Int = 24) {
    val lit = litSegments(dbfs, segments)
    Row(modifier.fillMaxWidth().height(14.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for (i in 0 until segments) {
            val on = i < lit
            val c = when (segmentZone(i, segments)) {
                MeterZone.SAFE -> Nx.Calypso
                MeterZone.WARM -> Nx.Yellow
                MeterZone.HOT -> Nx.Red
            }
            Box(Modifier.weight(1f).height(14.dp).background(if (on) c else Color(0xFF151C22), RoundedCornerShapeSm).border(1.dp, if (on) c.copy(alpha = 0.6f) else Nx.SteelLo, RoundedCornerShapeSm))
        }
    }
}

private val RoundedCornerShapeSm = androidx.compose.foundation.shape.RoundedCornerShape(1.5.dp)

@Composable
fun fireSliderColors(): SliderColors = SliderDefaults.colors(
    thumbColor = Nx.Yellow,
    activeTrackColor = Nx.Orange,
    inactiveTrackColor = Nx.SteelLo,
    activeTickColor = Color.Transparent,
    inactiveTickColor = Color.Transparent,
    disabledThumbColor = Nx.SteelHi,
    disabledActiveTrackColor = Nx.SteelHi,
    disabledInactiveTrackColor = Nx.SteelLo,
)

fun fmt(v: Double) = (if (v > 0) "+" else "") + "%.1f".format(v)

@Composable
fun Mono(text: String, color: Color = Nx.Muted, size: Int = 11, modifier: Modifier = Modifier) {
    Text(text, color = color, fontSize = size.sp, fontFamily = FontFamily.Monospace, modifier = modifier)
}

