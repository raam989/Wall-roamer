package io.github.raam989.wallpaperchanger

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** The orange Vid-Ripper palette, with the same names as there. */
@Immutable
data class Palette(
    val background: Color,
    val panel: Color,
    val border: Color,
    val control: Color,
    val controlBorder: Color,
    val text: Color,
    val grey: Color,
    val danger: Color,
    val track: Color,
    val selected: Color,
    val sidebar: Color,
    val navSelected: Color,
    val accent: Color,
    val accentText: Color,
    val ok: Color,
) {
    /** Text on the accent color. */
    val onAccent = Color(0xFF1B1B1E)
}

private val Dark = Palette(
    background = Color(0xFF1C1C1E), panel = Color(0xFF2A2A2D), border = Color(0xFF3D3D41),
    control = Color(0xFF38383C), controlBorder = Color(0xFF505056),
    text = Color(0xFFF2F2F4), grey = Color(0xFFA5A5AB), danger = Color(0xFFFF8078),
    track = Color(0xFF1F1F22), selected = Color(0xFF5A5A60),
    sidebar = Color(0xFF232326), navSelected = Color(0xFF533A1E),
    accent = Color(0xFFFF9001), accentText = Color(0xFFFFAC40), ok = Color(0xFF30D158),
)

private val Light = Palette(
    background = Color(0xFFF4F4F6), panel = Color(0xFFFFFFFF), border = Color(0xFFDDDDE2),
    control = Color(0xFFFBFBFC), controlBorder = Color(0xFFC6C6CC),
    text = Color(0xFF1D1D1F), grey = Color(0xFF636368), danger = Color(0xFFC40013),
    track = Color(0xFFE3E3E9), selected = Color(0xFFFDFDFE),
    sidebar = Color(0xFFEBEBEF), navSelected = Color(0xFFF6DDBD),
    accent = Color(0xFFF08A00), accentText = Color(0xFF8F4E00), ok = Color(0xFF1B7A32),
)

private val LocalPalette = staticCompositionLocalOf { Dark }

val palette: Palette
    @Composable get() = LocalPalette.current

val ButtonShape = RoundedCornerShape(10.dp)
val CardShape = RoundedCornerShape(14.dp)

@Composable
fun AppTheme(dark: Boolean, content: @Composable () -> Unit) {
    val p = if (dark) Dark else Light
    val base = if (dark) darkColorScheme() else lightColorScheme()
    MaterialTheme(
        colorScheme = base.copy(
            primary = p.accent, onPrimary = p.onAccent,
            background = p.background, onBackground = p.text,
            surface = p.panel, onSurface = p.text,
            surfaceVariant = p.control, onSurfaceVariant = p.grey,
            surfaceContainerLow = p.panel, surfaceContainerHigh = p.panel, surfaceContainerHighest = p.track,
            secondaryContainer = p.track,
            outline = p.controlBorder, outlineVariant = p.border, error = p.danger,
        ),
        shapes = Shapes(small = ButtonShape, medium = CardShape),
    ) {
        CompositionLocalProvider(LocalPalette provides p, content = content)
    }
}
