package cl.nexus.eq.ui

import androidx.compose.foundation.shape.CutCornerShape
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
 * Receptor estelar: frente de aluminio cepillado y nogal de un equipo hi-fi de los 80, montado en el casco
 * blindado de una nave. Verde agua = display encendido; ámbar = lámpara o aviso.
 */
object Nx {
    val Void = Color(0xFF07090B)
    val Hull = Color(0xFF1B1F23)
    val HullHi = Color(0xFF31383D)
    val HullLo = Color(0xFF0F1214)
    val Steel = Color(0xFF98A2A8)
    val SteelHi = Color(0xFFE8ECEC)
    val SteelLo = Color(0xFF485157)
    val Text = Color(0xFFECEFEE)
    val Dim = Color(0xFFA6B0B4)
    val Glow = Color(0xFF74F5E4)
    val GlowLo = Color(0xFF0E3B3D)
    val Lamp = Color(0xFFFFB350)
    val Alert = Color(0xFFFF7A5C)
    val Plasma = Color(0xFF4D8DFF)
    /** Vidrio de display apagado. */
    val Glass = Color(0xFF05100F)
    val Alu = Color(0xFFCFCABD)
    val AluHi = Color(0xFFECE8DD)
    val AluLo = Color(0xFF8F8A7D)
    val Ink = Color(0xFF1C1E1F)
    val InkDim = Color(0xFF4A4A44)

    val Cut = CutCornerShape(topStart = 12.dp, bottomEnd = 12.dp)
    val CutSm = RoundedCornerShape(3.dp)

    val SteelEdge: Brush = Brush.verticalGradient(listOf(Color(0xFF6C767C), Color(0xFF2A3034), Color(0xFF4A5358)))
    val AluFace: Brush = Brush.verticalGradient(listOf(AluHi, Alu, Color(0xFFB9B4A6)))
    val SteelFace: Brush = Brush.verticalGradient(listOf(Color(0xFFF1F3F2), Color(0xFFB9C0C3), Color(0xFF858E93)))
    val GlowFace: Brush = Brush.verticalGradient(listOf(Color(0xFF1C6C70), Color(0xFF0F4448), Color(0xFF082A2D)))

    val Panel = FontFamily(Font(R.font.panel, FontWeight.Normal))
    val Matrix = FontFamily(Font(R.font.matriz, FontWeight.Black))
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
            (0xFF shl 24) or ((88 * l).toInt() shl 16) or ((50 * l).toInt() shl 8) or (29 * l).toInt()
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
