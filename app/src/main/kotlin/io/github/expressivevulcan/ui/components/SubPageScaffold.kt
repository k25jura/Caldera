package io.github.expressivevulcan.ui.components

import androidx.compose.foundation.layout.Box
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
    content: @Composable () -> Unit,
) {
    val hazeState = rememberHazeState()
    PageScaffold(
        hazeState = hazeState,
        modifier = modifier,
        chrome = {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = ScreenMargin, vertical = 8.dp)
                    .fillMaxWidth(),
            ) {
                GlassCircleButton(
                    icon = R.drawable.ic_arrow_back,
                    contentDescription = stringResource(R.string.action_back),
                    onClick = onBack,
                    hazeState = hazeState,
                    modifier = Modifier.align(Alignment.CenterStart),
                )
                Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.pageHeaderFade().testTag("page_title"))
            }
            if (bottomBar != null) {
                Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().fillMaxWidth()) { bottomBar() }
            }
        },
        content = content,
    )
}
