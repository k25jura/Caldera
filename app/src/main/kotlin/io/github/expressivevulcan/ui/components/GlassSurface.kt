package io.github.expressivevulcan.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur

/** Defaults to on so a surface in a preview still shows the material it will ship with. */
val LocalGlassEnabled = staticCompositionLocalOf { true }

private const val GLASS_TINT_ALPHA = 0.6f
private const val RIM_ALPHA = 0.4f
private val BlurRadius = 22.dp

private fun frostedGlass(tint: Color) = HazeBlurStyle {
    blurRadius(BlurRadius)
    backgroundColor(tint)
    colorEffects(listOf(HazeColorEffect.tint(tint.copy(alpha = GLASS_TINT_ALPHA))))
    fallbackColorEffect(HazeColorEffect.tint(tint))
}

/**
 * The only place that draws frosted glass, reserved for floating controls. With glass off, or below
 * Android 12, it keeps its size and shape and paints a solid tone, so switching moves nothing.
 *
 * [state] must come from a source that is a sibling of this surface, never a parent.
 */
@Composable
fun GlassSurface(
    state: HazeState,
    shape: Shape,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val tint = MaterialTheme.colorScheme.surfaceContainerHigh
    val rim = MaterialTheme.colorScheme.outlineVariant.copy(alpha = RIM_ALPHA)
    val blurs = LocalGlassEnabled.current && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    Box(
        modifier = modifier
            .clip(shape)
            .then(
                if (blurs) {
                    Modifier.hazeBlur(HazeInput.Sources(state), frostedGlass(tint))
                } else {
                    Modifier.background(tint)
                },
            )
            .border(1.dp, rim, shape),
        content = content,
    )
}
