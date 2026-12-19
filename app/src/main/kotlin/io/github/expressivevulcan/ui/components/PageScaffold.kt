package io.github.expressivevulcan.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import io.github.expressivevulcan.ui.theme.LocalAppTokens

private const val FADE_STOPS = 16
private const val OPAQUE_EDGE = 0.2f
val ScreenMargin = 14.dp
private val ClearOfTopControls = 64.dp
private val ClearOfBottomControls = 92.dp
private val EdgeFadeBeyondSystemBar = 80.dp

/** Keeps a page's first and last rows clear of the floating controls. */
@Composable
fun pageContentPadding(extraTop: Dp = 0.dp) = PaddingValues(
    start = ScreenMargin,
    end = ScreenMargin,
    top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + ClearOfTopControls + extraTop,
    bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + ClearOfBottomControls,
)

/**
 * The page colour and [content] form the blur source. System-bar fades, [chrome] and the
 * [PageOverlay] sit above it.
 */
@Composable
fun PageScaffold(
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    chrome: @Composable BoxScope.() -> Unit = {},
    bottomFade: Boolean = true,
    content: @Composable () -> Unit,
) {
    val page = LocalAppTokens.current.pageBackground
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val overlay = remember(hazeState) { PageOverlay(hazeState) }

    // Text on this page has no Surface above it to pick up a readable default from.
    CompositionLocalProvider(
        LocalContentColor provides MaterialTheme.colorScheme.onSurface,
        LocalPageOverlay provides overlay,
    ) {
        Box(modifier.fillMaxSize().background(page)) {
            Box(Modifier.fillMaxSize().hazeSource(hazeState).background(page)) {
                content()
            }
            EdgeFade(
                page = page,
                fadesOutDownwards = true,
                height = top + EdgeFadeBeyondSystemBar,
                modifier = Modifier.align(Alignment.TopCenter),
            )
            if (bottomFade) EdgeFade(
                page = page,
                fadesOutDownwards = false,
                height = bottom + EdgeFadeBeyondSystemBar,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
            chrome()
            with(overlay) { Slots() }
        }
    }
}

@Composable
private fun EdgeFade(page: Color, fadesOutDownwards: Boolean, height: Dp, modifier: Modifier = Modifier) {
    // Tint the alpha ramp once. Interpolating page RGB at every stop dithers even an empty page.
    val brush = remember(fadesOutDownwards) { Brush.verticalGradient(easedFade(fadesOutDownwards)) }
    val tint = remember(page) { ColorFilter.tint(page) }
    Canvas(modifier.fillMaxWidth().height(height)) { drawRect(brush, colorFilter = tint) }
}

/** A smoothstep ramp avoids a hard line at the transparent edge. */
private fun easedFade(fadesOutDownwards: Boolean): List<Color> {
    val stops = List(FADE_STOPS) { index ->
        val position = index / (FADE_STOPS - 1f)
        val t = ((position - OPAQUE_EDGE) / (1f - OPAQUE_EDGE)).coerceAtLeast(0f)
        Color.White.copy(alpha = 1f - t * t * (3f - 2f * t))
    }
    return if (fadesOutDownwards) stops else stops.reversed()
}
