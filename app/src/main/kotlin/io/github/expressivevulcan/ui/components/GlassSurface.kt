package io.github.expressivevulcan.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.getValue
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

val LocalGlassTransparency = androidx.compose.runtime.compositionLocalOf { .65f }

private fun frostedGlass(tint: Color, page: Color, amount: Float, accent: Boolean) = HazeBlurStyle {
    blurRadius((24 - 12 * amount).dp)
    backgroundColor(page)
    // Keep an accent floor for white/dark button text, even above a contrasting list row.
    colorEffects(listOf(HazeColorEffect.tint(tint.copy(alpha = 1f - amount * if (accent) .32f else .91f))))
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
    accent: Boolean = false,
    enabled: Boolean = true,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    content: @Composable BoxScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val tint = if (accent && enabled) accentColor else scheme.surfaceContainerHigh
    val blurs = LocalGlassEnabled.current && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val amount by animateFloatAsState(if (blurs) LocalGlassTransparency.current else 0f,
        MaterialTheme.motionScheme.defaultEffectsSpec())
    val rim = remember(scheme, blurs, accent) {
        val glint = if (blurs) lerp(scheme.primary, Color.White, .72f) else scheme.outlineVariant
        Brush.linearGradient(listOf(glint.copy(alpha = if (blurs) .60f else .38f),
            scheme.outlineVariant.copy(alpha = .28f), glint.copy(alpha = if (blurs) .38f else .22f)))
    }
    val highlight = remember(scheme, accent) {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = if (accent) .15f else .085f),
            scheme.primary.copy(alpha = .03f), Color.Transparent, Color.White.copy(alpha = .04f)))
    }
    Box(modifier.clip(shape).border(1.dp, rim, shape), propagateMinConstraints = accent) {
        // The lens samples only the backdrop. Labels and icons never bend with their container.
        if (blurs && amount > 0f) {
            val page = LocalAppTokens.current.pageBackground
            val style = remember(tint, page, amount, accent) { frostedGlass(tint, page, amount, accent) }
            Box(Modifier.matchParentSize().liquidLens(shape == CircleShape)
                .hazeBlur(HazeInput.Sources(state), style).background(highlight))
        } else Box(Modifier.matchParentSize().background(tint))
        content()
    }
}

/** A moving indicator is already over a blurred background. Tint that layer without a second blur. */
@Composable
internal fun Modifier.glassIndicator(): Modifier {
    val tint = MaterialTheme.colorScheme.primary
    val amount = LocalGlassTransparency.current
    if (!LocalGlassEnabled.current || Build.VERSION.SDK_INT < Build.VERSION_CODES.S || amount == 0f) {
        return background(tint)
    }
    val edge = remember(tint) {
        Brush.linearGradient(listOf(Color.White.copy(alpha = .46f), tint.copy(alpha = .08f),
            Color.White.copy(alpha = .27f)))
    }
    val fill = remember(tint, amount) {
        Brush.verticalGradient(listOf(lerp(tint, Color.White, .12f).copy(alpha = 1 - amount * .2f),
            tint.copy(alpha = 1 - amount * .16f), tint.copy(alpha = 1 - amount * .3f)))
    }
    return background(fill).border(1.dp, edge, CircleShape)
}

/** Primary and tonal actions in the floating chrome share the same material. */
@Composable
internal fun GlassActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    padding: PaddingValues = PaddingValues(horizontal = 16.dp),
    tonal: Boolean = false,
    buttonModifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val colors = MaterialTheme.colorScheme
    GlassSurface(LocalPageOverlay.current.hazeState, CircleShape, modifier.pressScale(interaction),
        accent = true, enabled = enabled, accentColor = if (tonal) colors.secondaryContainer else colors.primary) {
        Button(onClick, modifier = buttonModifier, enabled = enabled, interactionSource = interaction, contentPadding = padding,
            colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent,
                contentColor = if (tonal) colors.onSecondaryContainer else colors.onPrimary,
                disabledContainerColor = Color.Transparent), content = content)
    }
}
