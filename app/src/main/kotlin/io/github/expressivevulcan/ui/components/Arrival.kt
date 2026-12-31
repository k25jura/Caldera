package io.github.expressivevulcan.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.ui.theme.AppSpring

private val ArrivalRise = 12.dp

/**
 * Shows [value], and when its [kind] changes, as a spinner giving way to lessons or an empty page to
 * rows, the old content fades out and the new one fades in, drifting up a little. A change within
 * one kind, such as new rows in a list, just recomposes. Nothing moves on the first composition, so
 * a page that opens with its data already there simply shows it.
 */
@Composable
fun <T> Arrival(
    value: T,
    kind: (T) -> Any?,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit,
) {
    val rise = with(LocalDensity.current) { ArrivalRise.roundToPx() }
    AnimatedContent(
        targetState = value,
        contentKey = kind,
        transitionSpec = {
            (fadeIn(AppSpring.stackFade()) + slideInVertically(AppSpring.view()) { rise })
                .togetherWith(fadeOut(AppSpring.stackFade()))
                .using(null)
        },
        label = "arrival",
        modifier = modifier,
    ) { shown ->
        content(shown)
    }
}
