package cl.nexus.eq.ui

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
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

/** Catedral de hierro: metal ennegrecido, bronce, hueso, cera roja y vidrio de vitral. */
object Nx {
    val Void = Color(0xFF08070A)
    val Iron = Color(0xFF17151A)
    val IronHi = Color(0xFF2C2931)
    val IronLo = Color(0xFF0E0C10)
    val Brass = Color(0xFFB38B45)
    val BrassHi = Color(0xFFF0D48A)
    val BrassLo = Color(0xFF5E4620)
    val Bone = Color(0xFFE9DFC7)
    val Ash = Color(0xFFAFA594)
    val Blood = Color(0xFFA3182A)
    val BloodHi = Color(0xFFE0485A)
    val Ember = Color(0xFFFF7A2F)
    val Candle = Color(0xFFFFC061)
    val GlassBlue = Color(0xFF3F7FD0)
    val GlassGreen = Color(0xFF45B58A)
    val GlassViolet = Color(0xFF8A5AC8)

    val Cut = CutCornerShape(9.dp)
    val CutSm = CutCornerShape(6.dp)

    val BrassEdge: Brush = Brush.linearGradient(listOf(BrassHi, BrassLo, Brass, BrassLo))
    val BrassFace: Brush = Brush.verticalGradient(listOf(BrassHi, Brass, BrassLo))
    val WaxFace: Brush = Brush.verticalGradient(listOf(Color(0xFFC92B40), Blood, Color(0xFF5E0B17)))

    val Gothic = FontFamily(Font(R.font.gotica, FontWeight.SemiBold))
    val Carved = FontFamily(Font(R.font.cinzel_bold, FontWeight.Bold))
    val Body = FontFamily(Font(R.font.texto, FontWeight.Normal), Font(R.font.texto_bold, FontWeight.Bold))

    /** Grano de hierro forjado: ruido generado una vez y repetido como textura. */
    val Grain: ShaderBrush by lazy {
        val n = 192
        val r = Random(7)
        val px = IntArray(n * n)
        for (y in 0 until n) for (x in 0 until n) {
            val streak = if (r.nextInt(90) == 0) 22 else 0
            val a = r.nextInt(16) + streak
            px[y * n + x] = (a shl 24) or if (r.nextBoolean()) 0xFFFFFF else 0x000000
        }
        val bmp: ImageBitmap = android.graphics.Bitmap.createBitmap(px, n, n, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
        ShaderBrush(ImageShader(bmp, TileMode.Repeated, TileMode.Repeated))
    }
}

@Composable
fun NexusTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Nx.BrassHi, onPrimary = Nx.Void, background = Nx.Void, surface = Nx.Iron, onSurface = Nx.Bone, onBackground = Nx.Bone,
            secondary = Nx.Ember, error = Nx.BloodHi, surfaceContainerHigh = Nx.Iron, onSurfaceVariant = Nx.Ash, outline = Nx.Brass,
        ),
        typography = MaterialTheme.typography.run {
            copy(bodyLarge = bodyLarge.merge(TextStyle(fontFamily = Nx.Body)), bodyMedium = bodyMedium.merge(TextStyle(fontFamily = Nx.Body)), headlineSmall = headlineSmall.merge(TextStyle(fontFamily = Nx.Gothic)), labelLarge = labelLarge.merge(TextStyle(fontFamily = Nx.Body, fontWeight = FontWeight.Bold)))
        },
        content = content,
    )
}
