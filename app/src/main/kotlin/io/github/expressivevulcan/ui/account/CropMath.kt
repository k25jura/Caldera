package io.github.expressivevulcan.ui.account

import io.github.expressivevulcan.data.CropFrame
import io.github.expressivevulcan.data.MAX_ZOOM
import io.github.expressivevulcan.data.clampFrame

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

/**
 * One gesture step, clamped. The radius is limited first and only the zoom it allows is applied,
 * so a pinch against a limit can't slide the photo.
 */
fun gestureFrame(
    frame: CropFrame,
    scale: Float,
    centroidX: Float,
    centroidY: Float,
    panX: Float,
    panY: Float,
    zoom: Float,
    imageWidth: Int,
    imageHeight: Int,
): CropFrame {
    val largest = minOf(imageWidth, imageHeight) / 2f
    val radius = (frame.radius / zoom).coerceIn(largest / MAX_ZOOM, largest)
    val moved = transformFrame(frame, scale, centroidX, centroidY, panX, panY, zoom = frame.radius / radius)
    return clampFrame(moved.copy(radius = radius), imageWidth, imageHeight)
}
