package io.github.expressivevulcan.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.ui.theme.LocalAppTokens

enum class TileTone { Primary, Tertiary, Error }

val TileCorner = 14.dp

/** A squircle icon tile. Pass an animated [corner] to morph it. */
@Composable
fun IconTile(
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    tone: TileTone = TileTone.Primary,
    corner: Dp = TileCorner,
) {
    val scheme = MaterialTheme.colorScheme
    val (container, content) = when (tone) {
        TileTone.Primary -> scheme.primary to scheme.onPrimary
        TileTone.Tertiary -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        TileTone.Error -> scheme.errorContainer to scheme.onErrorContainer
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(42.dp).clip(RoundedCornerShape(corner)).background(container),
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = content, modifier = Modifier.size(24.dp))
    }
}

enum class GradeTone { High, Neutral, Low }

@Composable
fun GradeChip(content: String, tone: GradeTone, modifier: Modifier = Modifier, large: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    val tokens = LocalAppTokens.current
    val (container, text) = when (tone) {
        GradeTone.High -> scheme.primary to scheme.onPrimary
        GradeTone.Neutral -> scheme.surfaceContainerHighest to scheme.onSurface
        GradeTone.Low -> tokens.lowGradeContainer to tokens.onLowGrade
    }
    val size = if (large) 42.dp else 32.dp
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(size)
            .defaultMinSize(minWidth = size)
            .clip(RoundedCornerShape(if (large) TileCorner else 12.dp))
            .background(container)
            .padding(horizontal = 6.dp),
    ) {
        Text(
            text = content,
            color = text,
            style = if (large) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleSmall,
            maxLines = 1,
        )
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = 10.dp, top = 8.dp, bottom = 2.dp),
    )
}
