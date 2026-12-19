package cl.nexus.eq.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

object Nx {
    val Bg = Color(0xFF080C0F)
    val Surface = Color(0xFF10161B)
    val Border = Color(0xFF1F2A33)
    val Text = Color(0xFFE6EDF2)
    val Muted = Color(0xFF8FA1AE)
    val Orange = Color(0xFFE55302)
    val Yellow = Color(0xFFF4AA00)
    val Calypso = Color(0xFF0098AA)
    val Red = Color(0xFFC13832)
    val Blue = Color(0xFF0072B1)
    val Shape = RoundedCornerShape(4.dp)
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
