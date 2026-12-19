package io.github.expressivevulcan.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.rememberHazeState
import io.github.expressivevulcan.R

internal val LocalPageHeaderAlpha = compositionLocalOf<(() -> Float)?> { null }

@Composable
internal fun Modifier.pageHeaderFade(): Modifier {
    val opacity = LocalPageHeaderAlpha.current ?: return this
    return graphicsLayer { alpha = opacity() }
}

/** A pushed page: a frosted back circle and centred title stay put while [content] scrolls beneath. */
@Composable
fun SubPageScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    bottomBar: (@Composable () -> Unit)? = null,
    onRefresh: (() -> Unit)? = null,
    bottomFade: Boolean = true,
    header: (@Composable BoxScope.() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val hazeState = rememberHazeState()
    PageScaffold(
        hazeState = hazeState,
        modifier = modifier,
        bottomFade = bottomFade,
        chrome = {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = ScreenMargin, vertical = 8.dp)
                    .fillMaxWidth(),
            ) {
                if (header != null) header() else {
                    GlassCircleButton(
                        icon = R.drawable.ic_arrow_back,
                        contentDescription = stringResource(R.string.action_back),
                        onClick = onBack,
                        hazeState = hazeState,
                        modifier = Modifier.align(Alignment.CenterStart),
                    )
                    Text(
                        title,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(horizontal = 52.dp).pageHeaderFade().testTag("page_title"),
                        maxLines = 1,
                        autoSize = TextAutoSize.StepBased(minFontSize = 15.sp, maxFontSize = MaterialTheme.typography.titleLarge.fontSize),
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (onRefresh != null) GlassCircleButton(
                        icon = R.drawable.ic_refresh,
                        contentDescription = stringResource(R.string.action_refresh),
                        onClick = onRefresh,
                        hazeState = hazeState,
                        modifier = Modifier.align(Alignment.CenterEnd),
                    )
                }
            }
            if (bottomBar != null) {
                Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().fillMaxWidth()) { bottomBar() }
            }
        },
        content = content,
    )
}
