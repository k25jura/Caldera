package io.github.expressivevulcan.ui.components

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import androidx.compose.ui.util.lerp

data class DetailRow(val label: String, val value: String)

private const val CLOSED_SCALE = 0.8f
private val SheetGap = 8.dp
private val SheetMaxWidth = 420.dp
private val SheetShape = RoundedCornerShape(28.dp)

/** Notes where a row sits, so a sheet can grow out of it. */
fun Modifier.trackBounds(bounds: MutableState<Rect>): Modifier = onGloballyPositioned { bounds.value = it.boundsInRoot() }

/**
 * A frosted card that grows from [anchor]. It closes itself and calls [onDismiss] once it has sprung
 * shut, so the caller can simply stop composing it. [rows] holds only what's known.
 */
@Composable
fun DetailSheet(anchor: Rect, title: String, subtitle: String?, rows: List<DetailRow>, onDismiss: () -> Unit) {
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val hazeState = LocalPageOverlay.current.hazeState
    val progress = remember { Animatable(0f) }
    var open by remember { mutableStateOf(true) }
    val dismiss by rememberUpdatedState(onDismiss)
    val bars = WindowInsets.systemBars

    LaunchedEffect(open) {
        progress.animateTo(if (open) 1f else 0f, spec)
        if (!open) dismiss()
    }

    PageOverlaySlot {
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
                    val position = menuPosition(
                        anchor = anchor.roundToIntRect(),
                        menu = IntSize(sheet.width, sheet.height),
                        page = IntSize(constraints.maxWidth, constraints.maxHeight),
                        gap = SheetGap.roundToPx(),
                        margin = margin,
                    )
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        val y = position.y.coerceIn(top, (constraints.maxHeight - bottom - sheet.height).coerceAtLeast(top))
                        sheet.placeRelativeWithLayer(IntOffset(position.x, y)) {
                            val scale = lerp(CLOSED_SCALE, 1f, progress.value)
                            scaleX = scale
                            scaleY = scale
                            alpha = progress.value.coerceIn(0f, 1f)
                            transformOrigin = TransformOrigin(
                                pivotFractionX = ((anchor.center.x - position.x) / sheet.width).coerceIn(0f, 1f),
                                pivotFractionY = if (y < anchor.top) 1f else 0f,
                            )
                        }
                    }
                }
                .testTag("detail_sheet")
                .widthIn(max = SheetMaxWidth),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            ) {
                Column {
                    Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    subtitle?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                rows.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = row.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = row.value,
                            style = MaterialTheme.typography.titleSmall,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}
