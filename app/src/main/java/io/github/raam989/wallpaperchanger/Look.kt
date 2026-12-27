package io.github.raam989.wallpaperchanger

import kotlin.math.max
import kotlin.math.min

/** How a picture is placed on the screen. */
enum class Fit {
    FILL, FIT, CENTER, STRETCH, TILE;

    /** Whether empty space may remain around the picture. */
    val leavesGaps get() = this == FIT || this == CENTER
}

/** What fills the empty space around a picture. */
enum class Bars { BLUR, BLACK }

data class Look(val fit: Fit = Fit.FILL, val bars: Bars = Bars.BLUR)

/** Settings of a single picture; null means "same as the folder". */
data class OwnLook(val fit: Fit? = null, val bars: Bars? = null)

/** Everything that is set for the pictures of one folder. */
data class FolderLook(
    val look: Look = Look(),
    val excluded: Set<String> = emptySet(),
    val own: Map<String, OwnLook> = emptyMap(),
) {
    fun of(image: String): Look {
        val single = own[image] ?: return look
        return Look(single.fit ?: look.fit, single.bars ?: look.bars)
    }

    fun withOwn(image: String, new: OwnLook) =
        copy(own = if (new == OwnLook()) own - image else own + (image to new))

    fun toggled(image: String) =
        copy(excluded = if (image in excluded) excluded - image else excluded + image)
}

/** A rectangle on the screen, in pixels. It may reach over the edges. */
data class Area(val left: Float, val top: Float, val width: Float, val height: Float)

private const val MIN_TILE = 32f

/** Where a picture of the given size has to be drawn on the screen. */
fun areas(fit: Fit, width: Int, height: Int, screenWidth: Int, screenHeight: Int): List<Area> {
    val w = width.toFloat()
    val h = height.toFloat()
    val sw = screenWidth.toFloat()
    val sh = screenHeight.toFloat()
    fun centered(scale: Float) =
        listOf(Area((sw - w * scale) / 2, (sh - h * scale) / 2, w * scale, h * scale))
    return when (fit) {
        Fit.FILL -> centered(max(sw / w, sh / h))
        Fit.FIT -> centered(min(sw / w, sh / h))
        Fit.CENTER -> centered(1f)
        Fit.STRETCH -> listOf(Area(0f, 0f, sw, sh))
        Fit.TILE -> {
            // At least two tiles fit in both directions, so it always looks like a pattern.
            val half = min(1f, min(sw / 2 / w, sh / 2 / h))
            val scale = max(half, MIN_TILE / min(w, h))
            val tileWidth = w * scale
            val tileHeight = h * scale
            buildList {
                var top = 0f
                while (top < sh) {
                    var left = 0f
                    while (left < sw) {
                        add(Area(left, top, tileWidth, tileHeight))
                        left += tileWidth
                    }
                    top += tileHeight
                }
            }
        }
    }
}
