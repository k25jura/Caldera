package io.github.expressivevulcan.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R

@Composable
internal fun UnreadDot(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.error) {
    val description = stringResource(R.string.unread_update)
    Box(modifier.size(6.dp).background(color, CircleShape).semantics { contentDescription = description })
}
