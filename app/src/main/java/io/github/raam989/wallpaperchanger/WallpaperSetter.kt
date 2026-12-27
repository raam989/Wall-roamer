package io.github.raam989.wallpaperchanger

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.hardware.display.DisplayManager
import android.net.Uri
import android.util.Size
import android.view.Display
import android.view.Surface
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** How strongly the blurred backdrop is darkened, so the picture stands out. */
const val BACKDROP_SHADE = 0x59000000

/** Loads an image at a sensible size and hands it to the system. */
object WallpaperSetter {
    @Throws(IOException::class)
    fun apply(context: Context, image: Uri, look: Look, homeScreen: Boolean, lockScreen: Boolean) {
        var which = 0
        if (homeScreen) which = which or WallpaperManager.FLAG_SYSTEM
        if (lockScreen) which = which or WallpaperManager.FLAG_LOCK
        if (which == 0) return

        val screen = screenSize(context)
        val bitmap = if (look.fit == Fit.FILL) fill(context, image, screen) else compose(context, image, look, screen)

        val jpeg = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 95, jpeg)
        val manager = WallpaperManager.getInstance(context)
        manager.setStream(ByteArrayInputStream(jpeg.toByteArray()), null, true, which)
    }

    /** The size of the display as it is held right now. */
    fun screenSize(context: Context): Size {
        val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
            ?: return Size(2000, 1200)
        val mode = display.mode
        val turned = display.rotation == Surface.ROTATION_90 || display.rotation == Surface.ROTATION_270
        return if (turned) Size(mode.physicalHeight, mode.physicalWidth) else Size(mode.physicalWidth, mode.physicalHeight)
    }

    /**
     * The short side of the picture covers the long side of the display, so it
     * fills the screen in both orientations and never has to be set again.
     */
    private fun fill(context: Context, image: Uri, screen: Size): Bitmap {
        val side = max(screen.width, screen.height)
        val bitmap = Images.decode(context, image) { w, h ->
            val scale = min(1f, side.toFloat() / min(w, h))
            val width = (w * scale).roundToInt()
            val height = (h * scale).roundToInt()
            // Of an extreme panorama only the middle would be visible, so load no more.
            val limit = panoramaLimit(width, height)
            val crop = if (max(width, height) > limit) middle(width, height, min(width, limit), min(height, limit)) else null
            Wanted(width, height, crop)
        }.bitmap
        return trimPanorama(bitmap)
    }

    /** Draws the finished screen, for the way the device is held right now. */
    private fun compose(context: Context, image: Uri, look: Look, screen: Size): Bitmap {
        val sw = screen.width
        val sh = screen.height
        val decoded = Images.decode(context, image) { w, h ->
            if (look.fit == Fit.CENTER) {
                Wanted(w, h, if (w > sw || h > sh) middle(w, h, min(w, sw), min(h, sh)) else null)
            } else {
                val area = areas(look.fit, w, h, sw, sh).first()
                Wanted(min(w, ceil(area.width).toInt()), min(h, ceil(area.height).toInt()))
            }
        }
        val picture = decoded.bitmap
        val result = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        canvas.drawColor(Color.BLACK)
        if (look.fit.leavesGaps && look.bars == Bars.BLUR) {
            val whole = RectF(0f, 0f, sw.toFloat(), sh.toFloat())
            canvas.drawBitmap(Images.backdrop(picture, sw, sh), null, whole, paint)
            canvas.drawColor(BACKDROP_SHADE)
        }
        // A centered picture was already cut to its visible part while loading.
        val center = look.fit == Fit.CENTER
        val width = if (center) picture.width else decoded.width
        val height = if (center) picture.height else decoded.height
        for (area in areas(look.fit, width, height, sw, sh)) {
            canvas.drawBitmap(picture, null, area.toRectF(), paint)
        }
        return result
    }

    private fun middle(w: Int, h: Int, width: Int, height: Int): Rect {
        val left = (w - width) / 2
        val top = (h - height) / 2
        return Rect(left, top, left + width, top + height)
    }

    private fun panoramaLimit(width: Int, height: Int) = (min(width, height) * 2.4f).roundToInt()

    /** Does the same cut on Android 8, which cannot do it while loading. */
    private fun trimPanorama(bitmap: Bitmap): Bitmap {
        val limit = panoramaLimit(bitmap.width, bitmap.height)
        if (max(bitmap.width, bitmap.height) <= limit) return bitmap
        val part = middle(bitmap.width, bitmap.height, min(bitmap.width, limit), min(bitmap.height, limit))
        return Bitmap.createBitmap(bitmap, part.left, part.top, part.width(), part.height())
    }
}
