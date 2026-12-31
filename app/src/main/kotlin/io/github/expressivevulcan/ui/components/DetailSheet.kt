package io.github.expressivevulcan.ui.components

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import io.github.expressivevulcan.ui.theme.AppSpring
import io.github.expressivevulcan.ui.theme.fine
import kotlin.math.roundToInt

/** [color] is for a value that has one of its own, such as an absence. */
data class DetailRow(val label: String, val value: String, @DrawableRes val icon: Int? = null, val color: Color = Color.Unspecified)

/** The sheet has taken the row's place this far into its opening. */
private const val TAKEN_OVER = 0.3f
/** How much of the spring's bounce past open shows in the sheet's size. */
private const val BOUNCE = 0.35f
private const val SCRIM_ALPHA = 0.32f
private val RowCorner = 16.dp
private val SheetMaxWidth = 480.dp
private val SheetCorner = 28.dp
private val SheetShape = RoundedCornerShape(SheetCorner)

/** The part of the sheet on show: the row's own box at first, then all of it. */
private class RevealShape(private val row: Rect, private val corner: Float, private val part: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val whole = Rect(Offset.Zero, size)
        return Outline.Rounded(RoundRect(lerp(row, whole, part), CornerRadius(corner)))
    }
}

/** Notes where a row sits, so a sheet can grow out of it. */
fun Modifier.trackBounds(bounds: MutableState<Rect>): Modifier = onGloballyPositioned { bounds.value = it.boundsInRoot() }

/**
 * A frosted card that opens over the row at [anchor], growing out of the row's own box until it covers it. It
 * floats above the page, so nothing around the row moves. It closes itself the same way back and calls
 * [onDismiss] once it is shut, so the caller can simply stop composing it. [rows] holds only what's known.
 */
@Composable
fun DetailSheet(anchor: Rect, title: String, subtitle: String?, rows: List<DetailRow>, onDismiss: () -> Unit) {
    val rowColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val scrim = MaterialTheme.colorScheme.scrim
    val hazeState = LocalPageOverlay.current.hazeState
    val progress = remember { Animatable(0f) }
    var open by remember { mutableStateOf(true) }
    val dismiss by rememberUpdatedState(onDismiss)
    val bars = WindowInsets.systemBars

    LaunchedEffect(open) {
        progress.animateTo(if (open) 1f else 0f, if (open) AppSpring.view<Float>().fine() else AppSpring.popAway<Float>().fine())
        if (!open) dismiss()
    }

    PageOverlaySlot {
        Box(Modifier.fillMaxSize().drawBehind { drawRect(scrim, alpha = SCRIM_ALPHA * progress.value.coerceIn(0f, 1f)) })
        if (open) {
            // Registered on opening, so it is the newest handler and beats the page's own.
            BackHandler { open = false }
            Box(
                Modifier
                    .testTag("detail_sheet_scrim")
                    .fillMaxSize()
                    .clickable(interactionSource = null, indication = null) { open = false },
            )
        }
        GlassSurface(
            state = hazeState,
            shape = SheetShape,
            modifier = Modifier
                .layout { measurable, constraints ->
                    val margin = ScreenMargin.roundToPx()
                    val width = (constraints.maxWidth - margin * 2).coerceAtMost(SheetMaxWidth.roundToPx())
                    val top = bars.getTop(this) + margin
                    val bottom = bars.getBottom(this) + margin
                    val sheet = measurable.measure(
                        constraints.copy(
                            minWidth = width,
                            maxWidth = width,
                            minHeight = 0,
                            maxHeight = (constraints.maxHeight - top - bottom).coerceAtLeast(0),
                        ),
                    )
                    val x = (constraints.maxWidth - width) / 2
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        // Over the row it came from, moved up only as far as it takes to fit.
                        val y = anchor.top.roundToInt().coerceIn(top, (constraints.maxHeight - bottom - sheet.height).coerceAtLeast(top))
                        val row = anchor.translate(-x.toFloat(), -y.toFloat())
                        sheet.placeWithLayer(IntOffset(x, y)) {
                            val part = progress.value
                            clip = part < 1f
                            shape = if (part < 1f) {
                                RevealShape(row, lerp(RowCorner.toPx(), SheetCorner.toPx(), part.coerceIn(0f, 1f)), part.coerceIn(0f, 1f))
                            } else {
                                SheetShape
                            }
                            alpha = (part / TAKEN_OVER).coerceIn(0f, 1f)
                            val scale = 1f + (part - 1f).coerceAtLeast(0f) * BOUNCE
                            scaleX = scale
                            scaleY = scale
                            transformOrigin = TransformOrigin(0.5f, (row.center.y / sheet.height).coerceIn(0f, 1f))
                        }
                    }
                }
                .testTag("detail_sheet")
                .widthIn(max = SheetMaxWidth),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    // Starts in the row's own colour and turns to glass as it grows.
                    .drawBehind { drawRect(rowColor, alpha = 1f - progress.value.coerceIn(0f, 1f)) }
                    .graphicsLayer { alpha = ((progress.value - TAKEN_OVER) / (1f - TAKEN_OVER)).coerceIn(0f, 1f) }
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
            ) {
                Column {
                    Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    subtitle?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                rows.forEach { SheetRow(it) }
            }
        }
    }
}

@Composable
private fun SheetRow(row: DetailRow) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        row.icon?.let { Icon(painterResource(it), null, Modifier.size(20.dp), row.color.takeOrElse { quiet }) }
        Text(row.label, style = MaterialTheme.typography.bodyMedium, color = quiet)
        Text(
            text = row.value,
            style = MaterialTheme.typography.titleSmall,
            color = row.color.takeOrElse { LocalContentColor.current },
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}
