package io.github.expressivevulcan.ui.account

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.rememberHazeState
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.CropFrame
import io.github.expressivevulcan.data.centredFrame
import io.github.expressivevulcan.ui.components.PageScaffold
import io.github.expressivevulcan.ui.components.ScreenMargin
import kotlin.math.roundToInt

/** The longest side of the photo the crop page shows; the saved picture is read again at full size. */
const val CROP_PREVIEW_SIDE = 2048

/** A sampled [preview] of a photo that is [width] by [height] upright, the pixels a [CropFrame] is in. */
class CropImage(val preview: ImageBitmap, val width: Int, val height: Int)

// The circle never touches the edges of its area, so the dimmed rim always shows around it.
private val CircleInset = 24.dp

// Only a moved frame is kept, so an untouched page keeps following the centre.
private val FrameSaver = Saver<CropFrame?, FloatArray>(
    save = { frame -> frame?.let { floatArrayOf(it.centerX, it.centerY, it.radius) } },
    restore = { CropFrame(it[0], it[1], it[2]) },
)

/**
 * The circle stays in the middle of the page and the photo moves under it: drag to move, pinch to
 * zoom. [image] is null while the photo loads, and Save waits for it.
 */
@Composable
fun CropScreen(
    image: CropImage?,
    onSave: (CropFrame) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var moved by rememberSaveable(stateSaver = FrameSaver) { mutableStateOf(null) }
    val frame = image?.let { moved ?: centredFrame(it.width, it.height) }

    // On the page colour and glow every other page has, rather than the darker plain surface. All of it is
    // chrome, above the edge fades, as nothing here scrolls under the status bar and nothing is glass.
    PageScaffold(rememberHazeState(), modifier, chrome = {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding(),
        ) {
            Text(
                stringResource(R.string.crop_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(vertical = 16.dp)
                    .testTag("page_title"),
            )
            val hint = stringResource(R.string.crop_hint)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("crop_area"),
            ) {
                if (image == null) {
                    LoadingIndicator()
                } else {
                    CropCanvas(image, frame = { moved ?: centredFrame(image.width, image.height) }, onMove = { moved = it })
                }
            }
            Text(
                hint,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(horizontal = ScreenMargin, vertical = 12.dp),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ScreenMargin, vertical = 8.dp),
            ) {
                OutlinedButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) }
                Button(onClick = { frame?.let(onSave) }, enabled = frame != null) { Text(stringResource(R.string.action_save)) }
            }
        }
    }) {}
}

/** The circle's radius on screen: as large as the area allows, inside [CircleInset]. */
private fun circleRadius(width: Int, height: Int, inset: Float) = (minOf(width, height) / 2f - inset).coerceAtLeast(1f)

@Composable
private fun CropCanvas(image: CropImage, frame: () -> CropFrame, onMove: (CropFrame) -> Unit) {
    // Read through [frame] at each step, as several moves can arrive before the next recomposition.
    val read by rememberUpdatedState(frame)
    val move by rememberUpdatedState(onMove)
    val description = stringResource(R.string.crop_photo_description)
    val dim = MaterialTheme.colorScheme.scrim.copy(alpha = 0.6f)
    Canvas(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .semantics { contentDescription = description }
            .pointerInput(image) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    val current = read()
                    val radius = circleRadius(size.width, size.height, CircleInset.toPx())
                    val moved = gestureFrame(
                        current,
                        scale = radius / current.radius,
                        centroidX = centroid.x - size.width / 2f,
                        centroidY = centroid.y - size.height / 2f,
                        panX = pan.x,
                        panY = pan.y,
                        zoom = zoom,
                        imageWidth = image.width,
                        imageHeight = image.height,
                    )
                    move(moved)
                }
            },
    ) {
        val frame = read()
        val radius = circleRadius(size.width.roundToInt(), size.height.roundToInt(), CircleInset.toPx())
        // Screen pixels per photo pixel: the frame's radius fills the circle.
        val scale = radius / frame.radius
        drawImage(
            image.preview,
            srcSize = IntSize(image.preview.width, image.preview.height),
            dstOffset = IntOffset((center.x - frame.centerX * scale).roundToInt(), (center.y - frame.centerY * scale).roundToInt()),
            dstSize = IntSize((image.width * scale).roundToInt(), (image.height * scale).roundToInt()),
            filterQuality = FilterQuality.Medium,
        )
        val hole = Path().apply { addOval(Rect(center, radius)) }
        clipPath(hole, ClipOp.Difference) { drawRect(dim) }
        // White reads on any photo, light theme or dark.
        drawCircle(Color.White, radius, center, style = Stroke(2.dp.toPx()))
    }
}
