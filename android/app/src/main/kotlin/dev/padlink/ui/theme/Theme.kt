// Theme.kt: PadLink Material 3 theme, the trackpad palette from the original screenshots, and pen canvas palettes.
package dev.padlink.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import dev.padlink.settings.PenCanvasColor

/** Trackpad surface colors. */
object PadColors {
    val Trackpad = Color(0xFF004B70)
    val Button = Color(0xFF3A7CA5)
    val ButtonPressed = Color(0xFF2A6189)
    val OnTrackpad = Color(0xFFCFE5FF)
    val PenCanvas = Color(0xFF001E30)
    val Letterbox = Color(0x33000000)
}

/** Pen canvas colors: [backdrop] behind the surface and rail, [surface] for the tablet, [content] for text, grid, and ink. */
data class PenCanvasPalette(val backdrop: Color, val surface: Color, val content: Color) {
    companion object {
        /** Palette for a canvas color setting; all share the dark, low-saturation look of the default blue. */
        fun of(color: PenCanvasColor): PenCanvasPalette = when (color) {
            PenCanvasColor.GREY -> PenCanvasPalette(Color(0xFF161B20), Color(0xFF3A4550), Color(0xFFE0E6EC))
            PenCanvasColor.BLUE -> PenCanvasPalette(PadColors.PenCanvas, PadColors.Trackpad, PadColors.OnTrackpad)
            PenCanvasColor.GREEN -> PenCanvasPalette(Color(0xFF0B241B), Color(0xFF1F5C45), Color(0xFFCDEFDF))
            PenCanvasColor.ORANGE -> PenCanvasPalette(Color(0xFF2E1706), Color(0xFF7A3E12), Color(0xFFFFDCC2))
            PenCanvasColor.RED -> PenCanvasPalette(Color(0xFF2E0C11), Color(0xFF7A2430), Color(0xFFFFD9DC))
        }
    }
}

private val LightColors = lightColorScheme(
    primary = Color(0xFF00658F),
    onPrimary = Color.White,
    primaryContainer = PadColors.OnTrackpad,
    onPrimaryContainer = Color(0xFF001E2E),
    secondary = PadColors.Button,
    background = Color(0xFFF6F8FB),
    surface = Color(0xFFF6F8FB),
    surfaceContainerLow = Color.White,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8BCEFF),
    onPrimary = Color(0xFF00344D),
    primaryContainer = PadColors.Trackpad,
    onPrimaryContainer = PadColors.OnTrackpad,
    secondary = PadColors.Button,
    background = Color(0xFF111418),
    surface = Color(0xFF111418),
    surfaceContainerLow = Color(0xFF1B2128),
)

/** Applies the PadLink color scheme, following the system dark mode. */
@Composable
fun PadLinkTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors, content = content)
}
