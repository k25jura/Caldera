package io.github.expressivevulcan.ui.account

import io.github.expressivevulcan.data.CropFrame
import io.github.expressivevulcan.data.MAX_ZOOM
import io.github.expressivevulcan.data.centredFrame
import io.github.expressivevulcan.data.clampFrame
import org.junit.Assert.assertEquals
import org.junit.Test

class CropMathTest {

    @Test
    fun frameCannotLeaveTheImage() {
        assertEquals(CropFrame(100f, 500f, 100f), clampFrame(CropFrame(-50f, 2000f, 100f), 800, 600))
        assertEquals(CropFrame(700f, 100f, 100f), clampFrame(CropFrame(900f, -10f, 100f), 800, 600))
    }

    @Test
    fun radiusIsCappedByTheShorterSide() {
        assertEquals(CropFrame(400f, 300f, 300f), clampFrame(CropFrame(400f, 300f, 1000f), 800, 600))
        assertEquals(CropFrame(300f, 400f, 300f), clampFrame(CropFrame(300f, 400f, 1000f), 600, 800))
    }

    @Test
    fun wideImageClampsHorizontally() {
        // The circle fills the height, so it can only slide sideways, and only as far as each edge.
        assertEquals(CropFrame(1750f, 250f, 250f), clampFrame(CropFrame(1990f, 100f, 250f), 2000, 500))
        assertEquals(CropFrame(250f, 250f, 250f), clampFrame(CropFrame(10f, 400f, 250f), 2000, 500))
        assertEquals(CropFrame(1000f, 250f, 250f), clampFrame(CropFrame(1000f, 250f, 250f), 2000, 500))
    }

    @Test
    fun zoomIsLimited() {
        val frame = clampFrame(CropFrame(400f, 300f, 1f), 800, 600)

        assertEquals(300f / MAX_ZOOM, frame.radius, 0.001f)
    }

    @Test
    fun centredFrameIsTheLargestCircleInTheMiddle() {
        assertEquals(CropFrame(500f, 300f, 300f), centredFrame(1000, 600))
    }

    @Test
    fun dragMovesThePhotoWithTheFinger() {
        // Two screen pixels per image pixel: a finger moving 40 px right shows 20 image px further left.
        val moved = transformFrame(CropFrame(500f, 500f, 100f), scale = 2f, centroidX = 0f, centroidY = 0f, panX = 40f, panY = -10f, zoom = 1f)

        assertEquals(CropFrame(480f, 505f, 100f), moved)
    }

    @Test
    fun pinchKeepsThePointUnderTheFingers() {
        val before = CropFrame(500f, 500f, 100f)
        // The fingers sit 100 screen px right of the circle's centre, over image x 550.
        val after = transformFrame(before, scale = 2f, centroidX = 100f, centroidY = 0f, panX = 0f, panY = 0f, zoom = 2f)

        assertEquals(50f, after.radius, 0.001f)
        // Now four screen px per image px, so 100 px right of the centre is 25 image px.
        assertEquals(550f, after.centerX + 100f / 4f, 0.001f)
        assertEquals(500f, after.centerY, 0.001f)
    }

    @Test
    fun pinchingPastTheLargestCircleDoesNotSlideThePhoto() {
        // Already as far out as it goes: a pinch in with the fingers off-centre must leave the frame alone.
        val largest = CropFrame(1000f, 300f, 300f)

        val after = gestureFrame(largest, scale = 2f, centroidX = 200f, centroidY = -150f, panX = 0f, panY = 0f, zoom = 0.5f, imageWidth = 2000, imageHeight = 600)

        assertEquals(largest, after)
    }

    @Test
    fun pinchingPastTheSmallestCircleDoesNotSlideThePhoto() {
        val smallest = CropFrame(1000f, 300f, 300f / MAX_ZOOM)

        val after = gestureFrame(smallest, scale = 2f, centroidX = 200f, centroidY = -150f, panX = 0f, panY = 0f, zoom = 3f, imageWidth = 2000, imageHeight = 600)

        assertEquals(smallest, after)
    }

    @Test
    fun pinchingUpToTheLimitUsesOnlyTheZoomLeft() {
        // From 200 to the cap of 300 is a zoom of 2/3, not the 1/2 asked for; the fingers' point stays put.
        val before = CropFrame(1000f, 300f, 200f)

        val after = gestureFrame(before, scale = 1f, centroidX = 30f, centroidY = 0f, panX = 0f, panY = 0f, zoom = 0.5f, imageWidth = 2000, imageHeight = 600)

        assertEquals(300f, after.radius, 0.001f)
        // Under the fingers before: 1000 + 30. After, at 300/200 times fewer screen px per photo px: 30 / (2/3).
        assertEquals(1030f, after.centerX + 30f / (2f / 3f), 0.01f)
    }
}
