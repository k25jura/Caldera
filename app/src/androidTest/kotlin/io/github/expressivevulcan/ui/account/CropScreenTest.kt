package io.github.expressivevulcan.ui.account

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.CropFrame
import io.github.expressivevulcan.data.ThemeMode
import io.github.expressivevulcan.ui.theme.ExpressiveVulcanTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CropScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val saved = mutableListOf<CropFrame>()
    private var cancelled = 0

    // The preview is a quarter of the 2000×1200 photo, as a sampled preview would be.
    private val image = CropImage(Bitmap.createBitmap(500, 300, Bitmap.Config.ARGB_8888).asImageBitmap(), width = 2000, height = 1200)

    private fun show(image: CropImage? = this.image) {
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                CropScreen(image, onSave = { saved += it }, onCancel = { cancelled++ })
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun cancelKeepsThePicture() {
        show()

        compose.onNodeWithText(context.getString(R.string.action_cancel)).performClick()

        assertEquals(1, cancelled)
        assertTrue(saved.isEmpty())
    }

    @Test
    fun saveUntouchedStoresTheCentre() {
        show()

        compose.onNodeWithText(context.getString(R.string.action_save)).performClick()

        assertEquals(listOf(CropFrame(1000f, 600f, 600f)), saved)
        assertEquals(0, cancelled)
    }

    @Test
    fun draggingMovesTheFrame() {
        show()

        compose.onNodeWithTag("crop_area").performTouchInput { swipeLeft() }
        compose.onNodeWithText(context.getString(R.string.action_save)).performClick()

        // The photo moved left under the circle, so the circle now sits further right on it.
        val frame = saved.single()
        assertTrue("moved right, was ${frame.centerX}", frame.centerX > 1000f)
        assertEquals(600f, frame.centerY, 0.5f)
        assertEquals(600f, frame.radius, 0.5f)
    }

    @Test
    fun loadingShowsNoSave() {
        show(image = null)

        compose.onNodeWithText(context.getString(R.string.action_cancel)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.action_save)).performClick()

        assertTrue(saved.isEmpty())
    }

    @Test
    fun resetPutsTheFrameBackInTheMiddle() {
        show()
        compose.onNodeWithText(context.getString(R.string.crop_reset)).assertIsNotEnabled()

        compose.onNodeWithTag("crop_area").performTouchInput { swipeLeft() }
        compose.onNodeWithText(context.getString(R.string.crop_reset)).performClick()
        compose.onNodeWithText(context.getString(R.string.action_save)).performClick()

        assertEquals(listOf(CropFrame(1000f, 600f, 600f)), saved)
    }
}
