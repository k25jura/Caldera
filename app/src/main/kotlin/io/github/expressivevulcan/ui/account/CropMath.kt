package io.github.expressivevulcan.ui.account

/** The circle a picture is cut to, in the upright photo's own pixels. */
data class CropFrame(val centerX: Float, val centerY: Float, val radius: Float)

/** How far the photo can be enlarged under the circle: the smallest circle is this part of the largest. */
const val MAX_ZOOM = 8f

/** The largest circle in the middle: the crop a picture gets when nothing is moved. */
fun centredFrame(imageWidth: Int, imageHeight: Int) =
    CropFrame(imageWidth / 2f, imageHeight / 2f, minOf(imageWidth, imageHeight) / 2f)

/** Keeps the whole circle on the photo, no wider than its shorter side and no smaller than [MAX_ZOOM] allows. */
fun clampFrame(frame: CropFrame, imageWidth: Int, imageHeight: Int): CropFrame {
    val largest = minOf(imageWidth, imageHeight) / 2f
    val radius = frame.radius.coerceIn(largest / MAX_ZOOM, largest)
    return CropFrame(
        centerX = frame.centerX.coerceIn(radius, imageWidth - radius),
        centerY = frame.centerY.coerceIn(radius, imageHeight - radius),
        radius = radius,
    )
}

/**
 * One step of a drag and pinch, before clamping. [scale] is screen pixels per photo pixel, the
 * centroid is measured from the circle's centre, and the photo point under the fingers stays there.
 */
fun transformFrame(
    frame: CropFrame,
    scale: Float,
    centroidX: Float,
    centroidY: Float,
    panX: Float,
    panY: Float,
    zoom: Float,
): CropFrame {
    val zoomed = scale * zoom
    val keep = 1f / scale - 1f / zoomed
    return CropFrame(
        centerX = frame.centerX + centroidX * keep - panX / zoomed,
        centerY = frame.centerY + centroidY * keep - panY / zoomed,
        radius = frame.radius / zoom,
    )
}
