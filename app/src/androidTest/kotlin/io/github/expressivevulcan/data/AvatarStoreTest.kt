package io.github.expressivevulcan.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class AvatarStoreTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val store = AvatarStore(context, Dispatchers.IO)
    private val id = "avatar-store-test"
    private val sources = File(context.cacheDir, "avatar-sources")

    @Before
    fun setUp() {
        sources.deleteRecursively()
        sources.mkdirs()
        clean()
    }

    @After
    fun tearDown() {
        sources.deleteRecursively()
        clean()
    }

    private fun clean() {
        File(context.filesDir, "avatars").listFiles { f -> f.name.startsWith(id) }?.forEach { it.delete() }
    }

    /** Top half red, bottom half blue, or left and right with [sideways]. */
    private fun picture(name: String, width: Int, height: Int, png: Boolean = true, sideways: Boolean = false): File {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint()
        paint.color = Color.RED
        if (sideways) canvas.drawRect(0f, 0f, width / 2f, height.toFloat(), paint) else canvas.drawRect(0f, 0f, width.toFloat(), height / 2f, paint)
        paint.color = Color.BLUE
        if (sideways) canvas.drawRect(width / 2f, 0f, width.toFloat(), height.toFloat(), paint) else canvas.drawRect(0f, height / 2f, width.toFloat(), height.toFloat(), paint)
        val file = File(sources, name)
        file.outputStream().use { bitmap.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 100, it) }
        return file
    }

    private fun decode(path: String) = BitmapFactory.decodeFile(path)

    @Test
    fun savesA512Square() = runBlocking {
        val path = store.save(id, Uri.fromFile(picture("wide.png", 1000, 600)))!!

        val bitmap = decode(path)
        assertEquals(512, bitmap.width)
        assertEquals(512, bitmap.height)
        assertTrue(path.contains("avatars"))
        assertTrue(path.endsWith(".jpg"))
    }

    @Test
    fun saveWithAFrameStoresThatArea() = runBlocking {
        val source = Uri.fromFile(picture("halves.png", 1000, 600, sideways = true))

        val bitmap = decode(store.save(id, source, CropFrame(centerX = 750f, centerY = 300f, radius = 200f))!!)

        assertEquals(512, bitmap.width)
        assertEquals(512, bitmap.height)
        val centre = bitmap.getPixel(256, 256)
        assertTrue("centre should be blue", Color.blue(centre) > 150 && Color.red(centre) < 100)
        // The circle sits wholly in the blue half, so even its left edge is blue.
        val edge = bitmap.getPixel(8, 256)
        assertTrue("left edge should be blue", Color.blue(edge) > 150 && Color.red(edge) < 100)
    }

    @Test
    fun noFrameKeepsTheCentreCrop() = runBlocking {
        val bitmap = decode(store.save(id, Uri.fromFile(picture("halves.png", 1000, 600, sideways = true)), null)!!)

        val left = bitmap.getPixel(100, 256)
        val right = bitmap.getPixel(412, 256)
        assertTrue("left should be red", Color.red(left) > 150 && Color.blue(left) < 100)
        assertTrue("right should be blue", Color.blue(right) > 150 && Color.red(right) < 100)
    }

    @Test
    fun aFrameIsReadInUprightPixels() = runBlocking {
        val file = picture("turned.jpg", 400, 200, png = false)
        // Upright, the picture is 200 wide and 400 tall with red on the right: a frame low and right is red.
        ExifInterface(file.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }

        val bitmap = decode(store.save(id, Uri.fromFile(file), CropFrame(centerX = 150f, centerY = 300f, radius = 40f))!!)

        val centre = bitmap.getPixel(256, 256)
        assertTrue("centre should be red", Color.red(centre) > 150 && Color.blue(centre) < 100)

        // Transposed, the top edge lands on the left instead: the same frame is blue, its mirror red.
        val mirrored = picture("mirrored.jpg", 400, 200, png = false)
        ExifInterface(mirrored.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_TRANSPOSE.toString())
            saveAttributes()
        }
        val source = Uri.fromFile(mirrored)

        val right = decode(store.save(id, source, CropFrame(centerX = 150f, centerY = 300f, radius = 40f))!!).getPixel(256, 256)
        val left = decode(store.save(id, source, CropFrame(centerX = 50f, centerY = 300f, radius = 40f))!!).getPixel(256, 256)
        assertTrue("right should be blue", Color.blue(right) > 150 && Color.red(right) < 100)
        assertTrue("left should be red", Color.red(left) > 150 && Color.blue(left) < 100)
    }

    @Test
    fun previewIsUprightAndSampled() = runBlocking {
        val file = picture("turned.jpg", 4000, 2000, png = false)
        ExifInterface(file.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }
        val source = Uri.fromFile(file)

        val preview = store.preview(source, maxSide = 1024)!!
        val size = store.uprightSize(source)!!

        assertEquals(2000, size.width)
        assertEquals(4000, size.height)
        assertTrue(preview.height <= 1024)
        assertTrue("upright, so taller than wide", preview.height > preview.width)
    }

    @Test
    fun previewOfJunkIsNull() = runBlocking {
        val junk = Uri.fromFile(File(sources, "junk.png").apply { writeText("not a picture") })

        assertNull(store.preview(junk, maxSide = 1024))
        assertNull(store.uprightSize(junk))
    }

    @Test
    fun appliesExifRotation() = runBlocking {
        val file = picture("turned.jpg", 400, 200, png = false)
        // Stored upright with red on top; "rotate 90" shows that top edge on the right.
        ExifInterface(file.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }

        val bitmap = decode(store.save(id, Uri.fromFile(file))!!)

        val right = bitmap.getPixel(480, 256)
        val left = bitmap.getPixel(30, 256)
        assertTrue("right should be red", Color.red(right) > 150 && Color.blue(right) < 100)
        assertTrue("left should be blue", Color.blue(left) > 150 && Color.red(left) < 100)
    }

    @Test
    fun unreadableReturnsNull() = runBlocking {
        val junk = File(sources, "junk.png").apply { writeText("not a picture") }

        assertNull(store.save(id, Uri.fromFile(junk)))
        assertNull(store.save(id, Uri.fromFile(File(sources, "missing.png"))))
        assertTrue(File(context.filesDir, "avatars").listFiles { f -> f.name.startsWith(id) }.orEmpty().isEmpty())
    }

    @Test
    fun unreadableLeavesTheCurrentPicture() = runBlocking {
        val first = store.save(id, Uri.fromFile(picture("a.png", 300, 300)))!!

        assertNull(store.save(id, Uri.fromFile(File(sources, "missing.png"))))

        assertTrue(File(first).exists())
    }

    @Test
    fun replacingKeepsOneFile() = runBlocking {
        val first = store.save(id, Uri.fromFile(picture("a.png", 300, 300)))!!
        val second = store.save(id, Uri.fromFile(picture("b.png", 600, 300)))!!

        val left = File(context.filesDir, "avatars").listFiles { f -> f.name.startsWith(id) }.orEmpty()
        assertEquals(1, left.size)
        assertEquals(second, left.single().path)
        assertTrue(first == second || !File(first).exists())
    }

    @Test
    fun deleteRemovesTheFile() = runBlocking {
        val path = store.save(id, Uri.fromFile(picture("a.png", 300, 300)))!!

        store.delete(path)
        store.delete(path)

        assertTrue(!File(path).exists())
    }
}
