package cl.nexus.eq.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cl.nexus.eq.R
import java.util.Random
import kotlin.math.sin

/**
 * Equipo hi-fi de alta gama de los 70 y 80: mueble de nogal, frente de aluminio champaña y vidrio negro con luz de
 * ampolleta. La única nota futurista es [Beam], un haz frío que dibuja el sonido sobre el dial.
 */
object Nx {
    val Void = Color(0xFF0B0908)
    val Hull = Color(0xFF1C1917)
    val HullHi = Color(0xFF2A2623)
    val HullLo = Color(0xFF141210)
    val Steel = Color(0xFFB3A892)
    val SteelHi = Color(0xFFF3EBDA)
    val SteelLo = Color(0xFF5C5345)
    val Text = Color(0xFFF1EADC)
    val Dim = Color(0xFFB8AE9D)
    /** Luz de ampolleta: todo lo encendido. */
    val Glow = Color(0xFFFFD28A)
    val GlowLo = Color(0xFF4A3516)
    val Lamp = Color(0xFFFFB04A)
    val Alert = Color(0xFFFF8468)
    /** Haz frío: curva y espectro. */
    val Beam = Color(0xFF8DEBFF)
    val Glass = Color(0xFF080706)
    val Ink = Color(0xFF241F18)
    val InkDim = Color(0xFF5F5441)

    val Cut = RoundedCornerShape(4.dp)
    val CutSm = RoundedCornerShape(3.dp)

    val SteelEdge: Brush = Brush.verticalGradient(listOf(Color(0xFF9A8B6C), Color(0xFF4B4232), Color(0xFF6F6349)))
    val AluFace: Brush = Brush.verticalGradient(listOf(Color(0xFFF3E9D3), Color(0xFFDDD0B4), Color(0xFFCBBC9C)))
    val SteelFace: Brush = Brush.verticalGradient(listOf(Color(0xFFF8F0DF), Color(0xFFD6C9AE), Color(0xFFA99A7B)))
    val GlowFace: Brush = Brush.verticalGradient(listOf(Color(0xFF7A5420), Color(0xFF533613), Color(0xFF35220B)))

    val Panel = FontFamily(Font(R.font.panel, FontWeight.Normal), Font(R.font.panel_bold, FontWeight.Bold))
    val Body = FontFamily(Font(R.font.cuerpo, FontWeight.Normal), Font(R.font.cuerpo_bold, FontWeight.Bold))

    private fun tile(w: Int, h: Int, px: (Int, Int) -> Int): ShaderBrush {
        val d = IntArray(w * h) { px(it % w, it / w) }
        return ShaderBrush(ImageShader(android.graphics.Bitmap.createBitmap(d, w, h, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
    }

    /** Cepillado horizontal: cada línea con su tono, más hebras sueltas. */
    val Brushed: ShaderBrush by lazy {
        val r = Random(4); val row = IntArray(256) { r.nextInt(46) - 23 }
        val run = IntArray(256 * 256); for (y in 0 until 256) { var v = 0; for (x in 0 until 256) { if (r.nextInt(26) == 0) v = r.nextInt(28) - 14; run[y * 256 + x] = v } }
        tile(256, 256) { x, y -> val v = row[y] + run[y * 256 + x]; (kotlin.math.abs(v).coerceAtMost(60) shl 24) or if (v > 0) 0xFFFFFF else 0x000000 }
    }

    /** Nogal: vetas verticales onduladas. */
    val Walnut: ShaderBrush by lazy {
        val r = Random(9); val g = DoubleArray(64) { r.nextDouble() }
        tile(64, 512) { x, y ->
            val u = (x + 5 * sin(y * 0.0123 * 2) + 2.5 * sin(y * 0.0491)).let { ((it % 64) + 64) % 64 }
            val a = g[u.toInt()]; val b = g[(u.toInt() + 1) % 64]; val k = a + (b - a) * (u % 1.0)
            val l = 0.55 + 0.55 * k
            (0xFF shl 24) or ((118 * l).toInt() shl 16) or ((66 * l).toInt() shl 8) or (36 * l).toInt()
        }
    }
}

@Composable
fun NexusTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Nx.Glow, onPrimary = Nx.Void, background = Nx.Void, surface = Nx.Hull, onSurface = Nx.Text, onBackground = Nx.Text,
            secondary = Nx.Lamp, error = Nx.Alert, surfaceContainerHigh = Nx.Hull, onSurfaceVariant = Nx.Dim, outline = Nx.Steel,
        ),
        typography = MaterialTheme.typography.run {
            copy(bodyLarge = bodyLarge.merge(TextStyle(fontFamily = Nx.Body)), bodyMedium = bodyMedium.merge(TextStyle(fontFamily = Nx.Body)), labelLarge = labelLarge.merge(TextStyle(fontFamily = Nx.Body, fontWeight = FontWeight.Bold)))
        },
        content = content,
    )
}
