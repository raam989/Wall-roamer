package io.github.raam989.wallpaperchanger

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.Log
import android.util.LruCache
import androidx.annotation.RequiresApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** The size to load a picture at, and optionally the only part that is needed. */
class Wanted(width: Int, height: Int, val crop: Rect? = null) {
    val width = max(1, width)
    val height = max(1, height)
}

/** A loaded picture together with the size of the original file. */
class Decoded(val bitmap: Bitmap, val width: Int, val height: Int)

object Images {
    /** Loads a picture. [want] gets the original size and answers with the size to load. */
    @Throws(IOException::class)
    fun decode(context: Context, image: Uri, want: (Int, Int) -> Wanted): Decoded =
        if (Build.VERSION.SDK_INT >= 28) decodeModern(context, image, want) else decodeLegacy(context, image, want)

    // ImageDecoder also applies the rotation stored in the photo.
    @RequiresApi(28)
    private fun decodeModern(context: Context, image: Uri, want: (Int, Int) -> Wanted): Decoded {
        var width = 0
        var height = 0
        val source = ImageDecoder.createSource(context.contentResolver, image)
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            width = info.size.width
            height = info.size.height
            val wanted = want(width, height)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            if (wanted.width != width || wanted.height != height) decoder.setTargetSize(wanted.width, wanted.height)
            if (wanted.crop != null) decoder.crop = wanted.crop
        }
        return Decoded(bitmap, width, height)
    }

    private fun decodeLegacy(context: Context, image: Uri, want: (Int, Int) -> Wanted): Decoded {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(image).use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("Unsupported image")
        val degrees = resolver.openInputStream(image)?.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
        val sideways = degrees == 90f || degrees == 270f
        val width = if (sideways) bounds.outHeight else bounds.outWidth
        val height = if (sideways) bounds.outWidth else bounds.outHeight
        val wanted = want(width, height)
        val options = BitmapFactory.Options().apply {
            inSampleSize = max(1, min(width / wanted.width, height / wanted.height))
        }
        val bitmap = resolver.openInputStream(image).use { BitmapFactory.decodeStream(it, null, options) }
            ?: throw IOException("Unsupported image")
        if (degrees == 0f) return Decoded(bitmap, width, height)
        val matrix = Matrix().apply { postRotate(degrees) }
        val upright = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        return Decoded(upright, width, height)
    }

    /** A tiny, strongly blurred copy that fills a screen of the given shape. */
    fun backdrop(source: Bitmap, screenWidth: Int, screenHeight: Int): Bitmap {
        val scale = 96f / max(screenWidth, screenHeight)
        val w = max(1, (screenWidth * scale).roundToInt())
        val h = max(1, (screenHeight * scale).roundToInt())
        val small = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val area = areas(Fit.FILL, source.width, source.height, w, h).first()
        Canvas(small).drawBitmap(source, null, area.toRectF(), Paint(Paint.FILTER_BITMAP_FLAG))
        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        repeat(3) {
            blurLines(pixels, lines = h, length = w, step = 1, lineStep = w)
            blurLines(pixels, lines = w, length = h, step = w, lineStep = 1)
        }
        small.setPixels(pixels, 0, w, 0, 0, w, h)
        return small
    }

    private fun blurLines(pixels: IntArray, lines: Int, length: Int, step: Int, lineStep: Int) {
        val radius = 4
        val copy = IntArray(length)
        for (line in 0 until lines) {
            val start = line * lineStep
            for (i in 0 until length) copy[i] = pixels[start + i * step]
            for (i in 0 until length) {
                var red = 0
                var green = 0
                var blue = 0
                for (k in i - radius..i + radius) {
                    val color = copy[k.coerceIn(0, length - 1)]
                    red += color shr 16 and 0xFF
                    green += color shr 8 and 0xFF
                    blue += color and 0xFF
                }
                val count = 2 * radius + 1
                pixels[start + i * step] =
                    (0xFF shl 24) or (red / count shl 16) or (green / count shl 8) or (blue / count)
            }
        }
    }
}

fun Area.toRectF() = RectF(left, top, left + width, top + height)

/** Loads and remembers small versions of the pictures for the screens of the app. */
object Thumbs {
    private val cache = object : LruCache<String, Decoded>(48 * 1024) {
        override fun sizeOf(key: String, value: Decoded) = value.bitmap.allocationByteCount / 1024
    }

    private val slots = Semaphore(3)

    fun cached(folder: String, image: String, side: Int): Decoded? = cache.get("$side|$folder|$image")

    /** The picture with its short side near [side] pixels, or null if it cannot be opened. */
    suspend fun load(context: Context, folder: String, image: String, side: Int): Decoded? {
        cached(folder, image, side)?.let { return it }
        return slots.withPermit {
            withContext(Dispatchers.IO) {
                try {
                    Images.decode(context, ImageFolder.imageUri(folder, image)) { w, h ->
                        val scale = min(1f, side.toFloat() / min(w, h))
                        Wanted((w * scale).roundToInt(), (h * scale).roundToInt())
                    }.also { cache.put("$side|$folder|$image", it) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Cannot load a preview", e)
                    null
                } catch (e: OutOfMemoryError) {
                    Log.w(TAG, "Preview too large", e)
                    null
                }
            }
        }
    }
}
