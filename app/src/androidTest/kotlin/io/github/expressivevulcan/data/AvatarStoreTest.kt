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

    /** Top half red, bottom half blue. */
    private fun picture(name: String, width: Int, height: Int, png: Boolean = true): File {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint()
        paint.color = Color.RED
        canvas.drawRect(0f, 0f, width.toFloat(), height / 2f, paint)
        paint.color = Color.BLUE
        canvas.drawRect(0f, height / 2f, width.toFloat(), height.toFloat(), paint)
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
