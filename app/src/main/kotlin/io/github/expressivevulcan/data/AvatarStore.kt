package io.github.expressivevulcan.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * The pictures chosen for accounts, one JPEG each under filesDir/avatars. Every save gets a new file
 * name, so the stored path changes and whatever shows the picture reloads it.
 */
class AvatarStore(private val context: Context, private val ioDispatcher: CoroutineDispatcher) {

    private val directory get() = File(context.filesDir, "avatars")

    /** The path of the new 512px square, or null when [source] can't be read: nothing changes then. */
    suspend fun save(accountId: String, source: Uri): String? = withContext(ioDispatcher) {
        val bitmap = try {
            decode(source)
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        } catch (_: OutOfMemoryError) {
            null
        } ?: return@withContext null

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

    private fun decode(source: Uri): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        // With inJustDecodeBounds the decode returns null by design: the answer is in [bounds].
        resolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        // Halving while the shorter side stays at or above the target keeps the later scale-down
        // sharp. The longer side is capped as well, so a panorama can't exhaust memory.
        var sample = 1
        while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= SIZE ||
            maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_SIDE
        ) sample *= 2
        val decoded = resolver.openInputStream(source)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null

        val orientation = resolver.openInputStream(source)?.use {
            try {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } catch (_: IOException) {
                ExifInterface.ORIENTATION_NORMAL
            }
        } ?: ExifInterface.ORIENTATION_NORMAL

        val matrix = Matrix().apply { orient(orientation) }
        // Orientation and crop together: the square is cut from the upright picture, the scale is last.
        val upright = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (upright !== decoded) decoded.recycle()
        val uprightSide = minOf(upright.width, upright.height)
        val square = Bitmap.createBitmap(
            upright,
            (upright.width - uprightSide) / 2,
            (upright.height - uprightSide) / 2,
            uprightSide,
            uprightSide,
        )
        if (square !== upright) upright.recycle()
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
    }
}
