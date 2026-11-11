package io.github.expressivevulcan.ui.components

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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import io.github.expressivevulcan.ui.theme.LocalAppTokens

private const val FADE_STOPS = 8
private const val GLOW_CENTRE_X = 0.3f
private const val GLOW_MID_ALPHA = 0.35f
val ScreenMargin = 14.dp
private val ClearOfTopControls = 64.dp
private val ClearOfBottomControls = 92.dp
internal val GlowHeight = 280.dp
private val TopFadeBelowStatusBar = 72.dp
private val BottomFadeAboveNavigationBar = 96.dp

/** Keeps a page's first and last rows clear of the floating controls. */
@Composable
fun pageContentPadding(extraTop: Dp = 0.dp) = PaddingValues(
    start = ScreenMargin,
    end = ScreenMargin,
    top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + ClearOfTopControls + extraTop,
    bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + ClearOfBottomControls,
)

/**
 * The ground of every page: page colour, ambient glow, [content], and edge fades, with [chrome]
 * floating above it all. The glow sits in the blur source so glass has something to pick up on an
 * empty page, and [chrome] sits outside it because a source must never contain its own glass. The
 * [PageOverlay] is drawn above everything.
 */
@Composable
fun PageScaffold(
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    chrome: @Composable BoxScope.() -> Unit = {},
    content: @Composable () -> Unit,
) {
    val page = LocalAppTokens.current.pageBackground
    val glow = LocalAppTokens.current.ambientGlow
    val overlay = remember(hazeState) { PageOverlay(hazeState) }

    // Text on this page has no Surface above it to pick up a readable default from.
    CompositionLocalProvider(
        LocalContentColor provides MaterialTheme.colorScheme.onSurface,
        LocalPageOverlay provides overlay,
    ) {
        Box(modifier.fillMaxSize().background(page)) {
            Box(Modifier.fillMaxSize().hazeSource(hazeState)) {
                AmbientGlow(glow, Modifier.fillMaxWidth().height(GlowHeight))
                content()
            }
            EdgeFade(
                colors = easedFade(page, fadesOutDownwards = true),
                height = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + TopFadeBelowStatusBar,
                modifier = Modifier.align(Alignment.TopCenter),
            )
            EdgeFade(
                colors = easedFade(page, fadesOutDownwards = false),
                height = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + BottomFadeAboveNavigationBar,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
            chrome()
            with(overlay) { Slots() }
        }
    }
}

@Composable
internal fun AmbientGlow(glow: Color, modifier: Modifier = Modifier) {
    Box(
        modifier.drawBehind {
            drawRect(
                // Reaches zero at the box's own bottom edge, so the glow can never show a cut line.
                Brush.radialGradient(
                    colors = listOf(glow, glow.copy(alpha = glow.alpha * GLOW_MID_ALPHA), glow.copy(alpha = 0f)),
                    center = Offset(size.width * GLOW_CENTRE_X, 0f),
                    radius = size.height,
                ),
            )
        },
    )
}

@Composable
private fun EdgeFade(colors: List<Color>, height: Dp, modifier: Modifier = Modifier) {
    val brush = remember(colors) { Brush.verticalGradient(colors) }
    Box(modifier.fillMaxWidth().height(height).background(brush))
}

/**
 * A smoothstep ramp in explicit stops. A two-stop gradient shows a hard line where it ends, and the
 * transparent end keeps the page's own colour so the middle never turns muddy.
 */
private fun easedFade(page: Color, fadesOutDownwards: Boolean): List<Color> {
    val stops = List(FADE_STOPS) { index ->
        val t = index / (FADE_STOPS - 1f)
        page.copy(alpha = 1f - t * t * (3f - 2f * t))
    }
    return if (fadesOutDownwards) stops else stops.reversed()
}
