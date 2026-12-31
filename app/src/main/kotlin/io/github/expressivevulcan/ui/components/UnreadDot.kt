package io.github.expressivevulcan.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.ui.theme.AppSpring

/** Marks one new thing. */
@Composable
internal fun UnreadDot(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.error) {
    val description = stringResource(R.string.unread_update)
    Box(modifier.size(8.dp).background(color, CircleShape).semantics { contentDescription = description })
}

private const val MAX_COUNT = 9

/** How many new things a page holds, on the button that opens it. It pops in, and out again once they have been seen. */
@Composable
internal fun UnreadBadge(
    count: Int,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.error,
    ink: Color = MaterialTheme.colorScheme.onError,
) {
    // Keeps its number while it leaves.
    var last by remember { mutableIntStateOf(count) }
    if (count > 0) last = count
    val description = stringResource(R.string.unread_update)
    val motion = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = count > 0,
        modifier = modifier,
        enter = scaleIn(AppSpring.pop()) + fadeIn(motion.fastEffectsSpec()),
        exit = scaleOut(AppSpring.popAway()) + fadeOut(motion.fastEffectsSpec()),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .defaultMinSize(16.dp, 16.dp)
                .background(color, CircleShape)
                .padding(horizontal = 4.dp)
                .clearAndSetSemantics { contentDescription = "$description: $last" },
        ) {
            Text(
                if (last > MAX_COUNT) "$MAX_COUNT+" else last.toString(),
                color = ink,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}
