package io.github.expressivevulcan.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.ui.theme.LocalAppTokens
import io.github.expressivevulcan.ui.theme.gradeColor
import io.github.expressivevulcan.ui.theme.readableOn

/** Marks every [RowIcon] so a device test can count the icons a page shows. */
internal const val ROW_ICON_TAG = "row_icon"

/** Marks every [RowNumber], whose colour a device test reads through [GlyphColorKey] rather than from pixels. */
internal const val ROW_NUMBER_TAG = "row_number"

/** The colour a [RowNumber] is drawn in. */
internal val GlyphColorKey = SemanticsPropertyKey<Color>("GlyphColor")
private var SemanticsPropertyReceiver.glyphColor by GlyphColorKey

/** [Change] is the colour of a lesson that changed, as its row's title has, and [OnAccent] is for a row filled with the accent. */
enum class GlyphTone { Primary, Error, Change, OnAccent }

private val GlyphWidth = 30.dp
private val MaxGradeWidth = 64.dp

@Composable
@ReadOnlyComposable
private fun GlyphTone.color(): Color = when (this) {
    GlyphTone.Primary -> MaterialTheme.colorScheme.primary
    GlyphTone.Error -> MaterialTheme.colorScheme.error
    GlyphTone.Change -> LocalAppTokens.current.onChangeContainer
    GlyphTone.OnAccent -> MaterialTheme.colorScheme.onPrimary
}

/** The leading part of a row: no shape behind it, so the glyph itself is the decoration. */
@Composable
fun RowIcon(@DrawableRes icon: Int, modifier: Modifier = Modifier, tone: GlyphTone = GlyphTone.Primary) {
    Icon(painterResource(icon), contentDescription = null, tint = tone.color(), modifier = modifier.testTag(ROW_ICON_TAG).size(28.dp))
}

@Composable
fun RowNumber(text: String, modifier: Modifier = Modifier, tone: GlyphTone = GlyphTone.Primary) {
    val color = tone.color()
    Text(
        text = text,
        color = color,
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = modifier.testTag(ROW_NUMBER_TAG).semantics { glyphColor = color }.widthIn(min = GlyphWidth),
    )
}

/**
 * A grade at the end of a row, in the teacher's colour, or the normal text colour when they set none.
 * A [tint] overrides both, for places where the column, not the teacher, sets the colour. An [unread] grade
 * sits on a filled circle, plain enough to spot in a long list.
 */
@Composable
fun GradeText(
    content: String,
    color: Int?,
    modifier: Modifier = Modifier,
    small: Boolean = false,
    tint: Color? = null,
    unread: Boolean? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val tokens = LocalAppTokens.current
    val shown = when {
        unread == true -> tokens.onUnreadDot
        else -> tint ?: color?.let { readableOn(gradeColor(it), scheme.surfaceContainerHigh, scheme.onSurface) } ?: scheme.onSurface
    }
    Text(
        text = content,
        color = shown,
        style = if (small) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = (if (small) modifier else modifier.widthIn(max = MaxGradeWidth))
            // Reserve the same box after a read so neighbouring chips never shift or expose more grades.
            .then(if (unread == null) Modifier else Modifier.unreadCircle(
                if (unread) tokens.unreadDot else Color.Transparent,
                if (small) SmallCirclePadding else CirclePadding,
            )),
    )
}

private val CirclePadding = 6.dp
private val SmallCirclePadding = 4.dp

/** A filled circle behind a short grade, or a pill when the grade is wider than it is tall. */
private fun Modifier.unreadCircle(color: Color, padding: Dp): Modifier =
    background(color, CircleShape)
        .layout { measurable, constraints ->
            val inner = measurable.measure(constraints.copy(minWidth = 0))
            val side = maxOf(inner.width, inner.height).coerceIn(constraints.minWidth, constraints.maxWidth)
            layout(side, inner.height) { inner.place((side - inner.width) / 2, 0) }
        }
        .padding(padding)
