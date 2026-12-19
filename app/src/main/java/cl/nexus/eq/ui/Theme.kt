package cl.nexus.eq.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Paleta metal · fuego · tecnología: acero oscuro con brasas (rojo, naranjo, amarillo) y LEDs calypso. */
object Nx {
    val Bg = Color(0xFF07090B)
    val Surface = Color(0xFF10161B)
    val PanelTop = Color(0xFF182027)
    val PanelBottom = Color(0xFF0D1217)
    val Border = Color(0xFF26323B)
    val SteelHi = Color(0xFF55646F)
    val SteelLo = Color(0xFF1B242B)
    val Text = Color(0xFFE9EEF2)
    val Muted = Color(0xFF8C9CA8)
    val Orange = Color(0xFFE55302)
    val Yellow = Color(0xFFF4AA00)
    val Calypso = Color(0xFF0098AA)
    val Red = Color(0xFFC13832)
    val Blue = Color(0xFF0072B1)
    val Shape = RoundedCornerShape(3.dp)

    val Fire: Brush = Brush.horizontalGradient(listOf(Red, Orange, Yellow))
    val FireV: Brush = Brush.verticalGradient(listOf(Yellow, Orange, Red))
    val Steel: Brush = Brush.linearGradient(listOf(SteelHi, SteelLo))
    val Metal: Brush = Brush.verticalGradient(listOf(Color(0xFFF2F6F9), Color(0xFF8FA0AD)))
}

@Composable
fun NexusTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Nx.Orange, onPrimary = Color.White, background = Nx.Bg, surface = Nx.Surface,
            onSurface = Nx.Text, onBackground = Nx.Text, secondary = Nx.Calypso, error = Nx.Red,
        ),
        content = content,
    )
}
