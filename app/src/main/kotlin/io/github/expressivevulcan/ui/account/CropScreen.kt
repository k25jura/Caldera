package io.github.expressivevulcan.ui.account

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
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
import io.github.expressivevulcan.ui.components.AmbientGlow
import io.github.expressivevulcan.ui.components.GlowHeight
import io.github.expressivevulcan.ui.components.PageScaffold
import io.github.expressivevulcan.ui.components.ScreenMargin
import io.github.expressivevulcan.ui.theme.LocalAppTokens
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
    // The bars float over the photo, so the circle keeps to the space between them.
    var topRoom by remember { mutableIntStateOf(0) }
    var bottomRoom by remember { mutableIntStateOf(0) }
    val page = LocalAppTokens.current.pageBackground

    PageScaffold(
        rememberHazeState(),
        modifier,
        chrome = {
            // The page's glow stays over the top of the photo, as it sits over every other page's content.
            AmbientGlow(LocalAppTokens.current.ambientGlow, Modifier.fillMaxWidth().height(GlowHeight))
            Text(
                stringResource(R.string.crop_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .onSizeChanged { topRoom = it.height }
                    .statusBarsPadding()
                    .padding(vertical = 16.dp)
                    .testTag("page_title"),
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .onSizeChanged { bottomRoom = it.height }
                    // Clear at the top, so the photo fades into the bar rather than stopping at an edge.
                    .background(Brush.verticalGradient(0f to Color.Transparent, BAR_FADE to page))
                    .navigationBarsPadding()
                    .padding(top = BarFade),
            ) {
                Text(
                    stringResource(R.string.crop_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = ScreenMargin, vertical = 12.dp),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = ScreenMargin, vertical = 8.dp),
                ) {
                    TextButton(onClick = { moved = null }, enabled = moved != null) { Text(stringResource(R.string.crop_reset)) }
                    Spacer(Modifier.weight(1f))
                    OutlinedButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) }
                    Button(onClick = { frame?.let(onSave) }, enabled = frame != null) { Text(stringResource(R.string.action_save)) }
                }
            }
        },
    ) {
        // Under the bars and the page's edge fades, so the photo runs on behind them.
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().testTag("crop_area")) {
            if (image == null) {
                LoadingIndicator()
            } else {
                CropCanvas(
                    image,
                    frame = { moved ?: centredFrame(image.width, image.height) },
                    room = { topRoom to bottomRoom },
                    onMove = { moved = it },
                )
            }
        }
    }
}

private val BarFade = 40.dp
private const val BAR_FADE = 0.35f

/** The circle's radius on screen: as large as the area allows, inside [CircleInset]. */
private fun circleRadius(width: Int, height: Int, inset: Float) = (minOf(width, height) / 2f - inset).coerceAtLeast(1f)

/** The space between the bars, whose heights [room] gives as top and bottom. */
private fun circleArea(width: Float, height: Float, room: Pair<Int, Int>): Rect {
    val top = room.first.toFloat().coerceAtMost(height / 2)
    val bottom = (height - room.second).coerceAtLeast(height / 2)
    return Rect(0f, top, width, bottom)
}

@Composable
private fun CropCanvas(image: CropImage, frame: () -> CropFrame, room: () -> Pair<Int, Int>, onMove: (CropFrame) -> Unit) {
    // Read through [frame] at each step, as several moves can arrive before the next recomposition.
    val read by rememberUpdatedState(frame)
    val move by rememberUpdatedState(onMove)
    val space by rememberUpdatedState(room)
    val description = stringResource(R.string.crop_photo_description)
    val dim = MaterialTheme.colorScheme.scrim.copy(alpha = 0.6f)
    Canvas(
        Modifier
            .fillMaxSize()
            .semantics { contentDescription = description }
            .pointerInput(image) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    val current = read()
                    val area = circleArea(size.width.toFloat(), size.height.toFloat(), space())
                    val radius = circleRadius(area.width.roundToInt(), area.height.roundToInt(), CircleInset.toPx())
                    val moved = gestureFrame(
                        current,
                        scale = radius / current.radius,
                        centroidX = centroid.x - area.center.x,
                        centroidY = centroid.y - area.center.y,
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
        val area = circleArea(size.width, size.height, space())
        val middle = area.center
        val radius = circleRadius(area.width.roundToInt(), area.height.roundToInt(), CircleInset.toPx())
        // Screen pixels per photo pixel: the frame's radius fills the circle.
        val scale = radius / frame.radius
        drawImage(
            image.preview,
            srcSize = IntSize(image.preview.width, image.preview.height),
            dstOffset = IntOffset((middle.x - frame.centerX * scale).roundToInt(), (middle.y - frame.centerY * scale).roundToInt()),
            dstSize = IntSize((image.width * scale).roundToInt(), (image.height * scale).roundToInt()),
            filterQuality = FilterQuality.Medium,
        )
        val hole = Path().apply { addOval(Rect(middle, radius)) }
        clipPath(hole, ClipOp.Difference) { drawRect(dim) }
        // White reads on any photo, light theme or dark.
        drawCircle(Color.White, radius, middle, style = Stroke(2.dp.toPx()))
    }
}
