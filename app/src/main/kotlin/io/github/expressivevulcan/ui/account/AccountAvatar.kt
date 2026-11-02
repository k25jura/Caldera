package io.github.expressivevulcan.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The one avatar every screen uses. [picturePath] is ignored until pictures can be chosen, so
 * callers can already pass it.
 */
@Composable
fun AccountAvatar(
    initials: String,
    @Suppress("UNUSED_PARAMETER") picturePath: String?,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val style = when {
        size >= 80.dp -> MaterialTheme.typography.displaySmall
        size >= 44.dp -> MaterialTheme.typography.titleMedium
        else -> MaterialTheme.typography.labelLarge
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
    ) {
        Text(initials, style = style, color = MaterialTheme.colorScheme.onPrimary)
    }
}
