package se.rakel.monitor

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Varningsfärger för nivå 1..4: gul -> orange -> djuporange -> röd. */
val LevelColors = listOf(
    Color(0xFFFFD54F),
    Color(0xFFFFA726),
    Color(0xFFFF7043),
    Color(0xFFE53935),
)
val UnlitColor = Color(0xFF232B35)
val BgColor = Color(0xFF0B0F14)
val SurfaceColor = Color(0xFF141A22)

private val Scheme = darkColorScheme(
    primary = Color(0xFFFFB300),
    onPrimary = Color(0xFF1A1200),
    background = BgColor,
    surface = SurfaceColor,
    onBackground = Color(0xFFE8EDF2),
    onSurface = Color(0xFFE8EDF2),
    secondary = Color(0xFF4FC3F7),
)

@Composable
fun RakelTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, content = content)
}
