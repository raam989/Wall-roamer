package io.github.raam989.wallpaperchanger

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.roundToInt

// The building blocks every screen is made of.

@Composable
fun Card(
    title: String? = null,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    aside: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        color = palette.panel,
        contentColor = palette.text,
        shape = CardShape,
        border = BorderStroke(1.dp, if (active) palette.accent else palette.border),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(16.dp)) {
            if (title != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        title, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f).semantics { heading() },
                    )
                    aside()
                }
            }
            content()
        }
    }
}

@Composable
fun PageTitle(title: String, subtitle: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            title, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold,
            color = palette.text, modifier = Modifier.semantics { heading() },
        )
        Hint(subtitle)
    }
}

/** Small grey title in capitals. */
@Composable
fun GroupTitle(text: String) = Text(
    text.uppercase(Locale.getDefault()),
    fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp, color = palette.grey,
)

@Composable
fun Hint(text: String, modifier: Modifier = Modifier) =
    Text(text, fontSize = 15.sp, lineHeight = 21.sp, color = palette.grey, modifier = modifier)

@Composable
fun Warning(text: String) =
    Text(text, fontSize = 15.sp, lineHeight = 21.sp, color = palette.danger)

@Composable
fun MainButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(
        onClick, shape = ButtonShape,
        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent),
        modifier = modifier.heightIn(min = 50.dp),
    ) { Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
}

@Composable
fun SmallButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(
        onClick, enabled = enabled, shape = ButtonShape,
        border = BorderStroke(1.dp, if (enabled) palette.controlBorder else palette.border),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = palette.control, contentColor = palette.text),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        modifier = modifier.heightIn(min = 48.dp),
    ) { Text(text, fontSize = 15.sp, textAlign = TextAlign.Center) }
}

/** Options side by side, one of them selected. */
@Composable
fun <T> Segmented(
    options: List<Pair<T, String>>,
    selected: T,
    label: String,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
    onPick: (T) -> Unit,
) {
    Row(
        modifier.background(palette.track, ButtonShape).padding(3.dp)
            .selectableGroup().semantics { contentDescription = label },
    ) {
        for ((value, text) in options) {
            val on = value == selected
            val fill = when {
                !on -> Color.Transparent
                accent -> palette.accent
                else -> palette.selected
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.weight(1f).heightIn(min = 44.dp).clip(ButtonShape).background(fill)
                    .selectable(on, role = Role.RadioButton) { if (!on) onPick(value) }.padding(horizontal = 4.dp),
            ) {
                Text(
                    text, fontSize = 15.sp, textAlign = TextAlign.Center, maxLines = 1,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                    color = if (!on) palette.grey else if (accent) palette.onAccent else palette.text,
                )
            }
        }
    }
}

@Composable
fun OnOff(label: String, on: Boolean, modifier: Modifier = Modifier, accent: Boolean = false, onChange: (Boolean) -> Unit) =
    Segmented(
        listOf(false to stringResource(R.string.off), true to stringResource(R.string.on)),
        on, label, modifier.width(116.dp), accent && on, onChange,
    )

@Composable
fun OnOffRow(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, fontSize = 16.sp, modifier = Modifier.weight(1f))
        OnOff(label, on, onChange = onChange)
    }
}

/** Options as buttons in rows, for texts that do not fit next to each other. */
@Composable
fun <T> OptionGrid(options: List<Pair<T, String>>, selected: T, columns: Int, onPick: (T) -> Unit) {
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (line in options.chunked(columns)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((value, text) in line) {
                    val on = value == selected
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).clip(ButtonShape)
                            .background(if (on) palette.navSelected else palette.control)
                            .border(1.dp, if (on) palette.accent else palette.controlBorder, ButtonShape)
                            .selectable(on, role = Role.RadioButton) { if (!on) onPick(value) }.padding(horizontal = 4.dp),
                    ) {
                        Text(text, fontSize = 15.sp, textAlign = TextAlign.Center, color = palette.text)
                    }
                }
                repeat(columns - line.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun fitNames(): List<Pair<Fit, String>> = listOf(
    Fit.FILL to stringResource(R.string.fit_fill),
    Fit.FIT to stringResource(R.string.fit_fit),
    Fit.CENTER to stringResource(R.string.fit_center),
    Fit.STRETCH to stringResource(R.string.fit_stretch),
    Fit.TILE to stringResource(R.string.fit_tile),
)

@Composable
fun barNames(): List<Pair<Bars, String>> =
    listOf(Bars.BLUR to stringResource(R.string.bars_blur), Bars.BLACK to stringResource(R.string.bars_black))

// --- Pictures -------------------------------------------------------------

/** Loads a small version of a picture; null until it is ready. */
@Composable
fun rememberThumb(folder: String, image: String, side: Int): Decoded? {
    val context = LocalContext.current.applicationContext
    val thumb by produceState(Thumbs.cached(folder, image, side), folder, image, side) {
        value = Thumbs.load(context, folder, image, side)
    }
    return thumb
}

/** The picture the way it will look on the screen of this device. */
@Composable
fun ScreenPreview(folder: String, image: String, look: Look, description: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val screen = remember(configuration) { WallpaperSetter.screenSize(context) }
    val thumb = rememberThumb(folder, image, side = 700)
    val picture = remember(thumb) { thumb?.bitmap?.asImageBitmap() }
    val blurred = look.fit.leavesGaps && look.bars == Bars.BLUR
    val backdrop = remember(thumb, screen, blurred) {
        thumb?.takeIf { blurred }?.let { Images.backdrop(it.bitmap, screen.width, screen.height).asImageBitmap() }
    }
    Canvas(
        modifier.aspectRatio(screen.width.toFloat() / screen.height).clip(ButtonShape)
            .background(Color.Black).semantics { contentDescription = description },
    ) {
        if (thumb == null || picture == null) return@Canvas
        val scale = size.width / screen.width
        clipRect {
            if (backdrop != null) {
                drawImage(backdrop, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
                drawRect(Color(BACKDROP_SHADE))
            }
            for (area in areas(look.fit, thumb.width, thumb.height, screen.width, screen.height)) {
                drawImage(
                    picture,
                    dstOffset = IntOffset((area.left * scale).roundToInt(), (area.top * scale).roundToInt()),
                    dstSize = IntSize(
                        (area.width * scale).roundToInt().coerceAtLeast(1),
                        (area.height * scale).roundToInt().coerceAtLeast(1),
                    ),
                )
            }
        }
    }
}
