package io.github.expressivevulcan.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.util.Size
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt

/**
 * The pictures chosen for accounts, one JPEG each under filesDir/avatars. Every save gets a new file
 * name, so the stored path changes and whatever shows the picture reloads it.
 */
class AvatarStore(private val context: Context, private val ioDispatcher: CoroutineDispatcher) {

    private val directory get() = File(context.filesDir, "avatars")

    /**
     * The path of the new 512px square, or null when [source] can't be read: nothing changes then.
     * [frame] is the circle to keep, in the upright photo's pixels; null keeps the centre.
     */
    suspend fun save(accountId: String, source: Uri, frame: CropFrame? = null): String? = withContext(ioDispatcher) {
        val bitmap = readable { decode(source, frame) } ?: return@withContext null

        var partial: File? = null
        try {
            directory.mkdirs()
            val target = File(directory, "$accountId-${System.currentTimeMillis()}.jpg")
            val written = File.createTempFile("$accountId-", ".part", directory)
            partial = written
            written.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, QUALITY, it)) }
            if (!written.renameTo(target)) {
                return@withContext null
            }
            directory.listFiles { file -> file.name.startsWith("$accountId-") && file.name.endsWith(".jpg") && file != target }?.forEach { it.delete() }
            target.path
        } catch (_: IOException) {
            null
        } catch (_: IllegalStateException) {
            null
        } finally {
            bitmap.recycle()
            // Gone after a rename; left behind only when the write failed.
            partial?.delete()
        }
    }

    fun delete(path: String) {
        File(path).delete()
    }

    /** The photo upright, sampled down until its longer side fits [maxSide], for the crop page to show. */
    suspend fun preview(source: Uri, maxSide: Int): Bitmap? = withContext(ioDispatcher) {
        readable {
            val photo = inspect(source) ?: return@readable null
            var sample = 1
            while (maxOf(photo.width, photo.height) / sample > maxSide) sample *= 2
            upright(source, photo, sample)
        }
    }

    /** The photo's size the way it is shown, with the EXIF turn applied: what a [CropFrame] is measured in. */
    suspend fun uprightSize(source: Uri): Size? = withContext(ioDispatcher) {
        readable { inspect(source)?.let { Size(it.width, it.height) } }
    }

    private inline fun <T : Any> readable(read: () -> T?): T? = try {
        read()
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    } catch (_: OutOfMemoryError) {
        null
    }

    /** The stored size and EXIF orientation; [width] and [height] are the upright ones. */
    private class Photo(val storedWidth: Int, val storedHeight: Int, val orientation: Int) {
        private val turned = orientation in TURNED
        val width get() = if (turned) storedHeight else storedWidth
        val height get() = if (turned) storedWidth else storedHeight
    }

    private fun inspect(source: Uri): Photo? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        // With inJustDecodeBounds the decode returns null by design: the answer is in [bounds].
        resolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val orientation = resolver.openInputStream(source)?.use {
            try {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } catch (_: IOException) {
                ExifInterface.ORIENTATION_NORMAL
            }
        } ?: ExifInterface.ORIENTATION_NORMAL
        return Photo(bounds.outWidth, bounds.outHeight, orientation)
    }

    private fun upright(source: Uri, photo: Photo, sample: Int): Bitmap? {
        val decoded = context.contentResolver.openInputStream(source)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        val matrix = Matrix().apply { orient(photo.orientation) }
        val upright = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (upright !== decoded) decoded.recycle()
        return upright
    }

    private fun decode(source: Uri, frame: CropFrame?): Bitmap? {
        val photo = inspect(source) ?: return null
        val circle = clampFrame(frame ?: centredFrame(photo.width, photo.height), photo.width, photo.height)
        val diameter = circle.radius * 2
        val region = storedSquare(photo, circle)

        // Halving while the circle stays at or above the target keeps the later scale-down sharp.
        // The longer side is capped as well, so a panorama can't exhaust memory.
        var sample = 1
        while (diameter / (sample * 2) >= SIZE || maxOf(region.width(), region.height()) / sample > MAX_SIDE) sample *= 2
        // Only the square is read where the format allows, so a close crop of a big photo stays small.
        val cut = readRegion(source, region, sample) ?: readWholeAndCut(source, photo, region, sample) ?: return null

        // Orientation after the cut, on the square alone; the scale is last.
        val matrix = Matrix().apply { orient(photo.orientation) }
        val square = Bitmap.createBitmap(cut, 0, 0, cut.width, cut.height, matrix, true)
        if (square !== cut) cut.recycle()
        val scaled = Bitmap.createScaledBitmap(square, SIZE, SIZE, true)
        // JPEG has no alpha, so a transparent PNG would turn black without a backdrop.
        val flat = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        Canvas(flat).apply {
            drawColor(Color.WHITE)
            drawBitmap(scaled, 0f, 0f, null)
        }
        scaled.recycle()
        if (scaled !== square) square.recycle()
        return flat
    }

    /** The circle's square in the stored picture's pixels: [circle] is upright, so the EXIF turn is undone. */
    private fun storedSquare(photo: Photo, circle: CropFrame): Rect {
        val toUpright = Matrix().apply { orient(photo.orientation) }
        // The turn alone moves the picture off the origin; createBitmap moves it back, and so does this.
        val bounds = RectF(0f, 0f, photo.storedWidth.toFloat(), photo.storedHeight.toFloat())
        toUpright.mapRect(bounds)
        toUpright.postTranslate(-bounds.left, -bounds.top)
        val toStored = Matrix().also { toUpright.invert(it) }
        val square = RectF(circle.centerX - circle.radius, circle.centerY - circle.radius, circle.centerX + circle.radius, circle.centerY + circle.radius)
        toStored.mapRect(square)
        val left = square.left.roundToInt().coerceIn(0, photo.storedWidth - 1)
        val top = square.top.roundToInt().coerceIn(0, photo.storedHeight - 1)
        return Rect(
            left,
            top,
            square.right.roundToInt().coerceIn(left + 1, photo.storedWidth),
            square.bottom.roundToInt().coerceIn(top + 1, photo.storedHeight),
        )
    }

    /** Null when the format has no region decoder (GIF, for one), and the whole picture is read instead. */
    private fun readRegion(source: Uri, region: Rect, sample: Int): Bitmap? = try {
        context.contentResolver.openInputStream(source)?.use { stream ->
            @Suppress("DEPRECATION") // The replacement needs API 31.
            val decoder = BitmapRegionDecoder.newInstance(stream, false) ?: return null
            try {
                decoder.decodeRegion(region, BitmapFactory.Options().apply { inSampleSize = sample })
            } finally {
                decoder.recycle()
            }
        }
    } catch (_: IOException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun readWholeAndCut(source: Uri, photo: Photo, region: Rect, regionSample: Int): Bitmap? {
        var sample = regionSample
        while (maxOf(photo.storedWidth, photo.storedHeight) / sample > MAX_SIDE) sample *= 2
        val whole = context.contentResolver.openInputStream(source)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        // The decoder rounds sampled sizes its own way, so the square follows the real ratio.
        val ratio = whole.width.toFloat() / photo.storedWidth
        val left = (region.left * ratio).roundToInt().coerceIn(0, whole.width - 1)
        val top = (region.top * ratio).roundToInt().coerceIn(0, whole.height - 1)
        val cut = Bitmap.createBitmap(
            whole,
            left,
            top,
            (region.width() * ratio).roundToInt().coerceIn(1, whole.width - left),
            (region.height() * ratio).roundToInt().coerceIn(1, whole.height - top),
        )
        if (cut !== whole) whole.recycle()
        return cut
    }

    private fun Matrix.orient(orientation: Int) {
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                setRotate(90f)
                postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                setRotate(-90f)
                postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> setRotate(-90f)
        }
    }

    private companion object {
        const val SIZE = 512
        const val MAX_SIDE = 4096
        const val QUALITY = 90

        // EXIF turns that swap the width and height.
        val TURNED = setOf(
            ExifInterface.ORIENTATION_TRANSPOSE,
            ExifInterface.ORIENTATION_ROTATE_90,
            ExifInterface.ORIENTATION_TRANSVERSE,
            ExifInterface.ORIENTATION_ROTATE_270,
        )
    }
}
