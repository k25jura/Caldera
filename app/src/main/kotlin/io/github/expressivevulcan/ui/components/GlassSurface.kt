package io.github.expressivevulcan.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import io.github.expressivevulcan.ui.theme.LocalAppTokens

/** Defaults to on so a surface in a preview still shows the material it will ship with. */
val LocalGlassEnabled = staticCompositionLocalOf { true }

private const val GLASS_TINT_ALPHA = 0.34f
private const val GLASS_HIGHLIGHT_ALPHA = 0.1f
private const val RIM_ALPHA = 0.4f
private val BlurRadius = 22.dp

private fun frostedGlass(tint: Color, page: Color) = HazeBlurStyle {
    blurRadius(BlurRadius)
    backgroundColor(page)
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
    val blurs = LocalGlassEnabled.current && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val scheme = MaterialTheme.colorScheme
    val rim = if (blurs) lerp(scheme.outlineVariant, scheme.primary, 0.2f) else scheme.outlineVariant
    val highlight = remember(scheme.primary) {
        Brush.verticalGradient(listOf(scheme.primary.copy(alpha = GLASS_HIGHLIGHT_ALPHA), scheme.primary.copy(alpha = 0f)))
    }

    Box(
        modifier = modifier
            .clip(shape)
            .then(
                if (blurs) {
                    Modifier
                        .hazeBlur(HazeInput.Sources(state), frostedGlass(tint, LocalAppTokens.current.pageBackground))
                        .background(highlight)
                } else {
                    Modifier.background(tint)
                },
            )
            .border(1.dp, rim.copy(alpha = RIM_ALPHA), shape),
        content = content,
    )
}
