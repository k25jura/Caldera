package io.github.expressivevulcan.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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

/** [Change] is the colour of a lesson that changed, as its row's title has. */
enum class GlyphTone { Primary, Error, Change }

private val GlyphWidth = 30.dp
private val MaxGradeWidth = 64.dp

@Composable
@ReadOnlyComposable
private fun GlyphTone.color(): Color = when (this) {
    GlyphTone.Primary -> MaterialTheme.colorScheme.primary
    GlyphTone.Error -> MaterialTheme.colorScheme.error
    GlyphTone.Change -> LocalAppTokens.current.onChangeContainer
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
 * A [tint] overrides both, for places where the column, not the teacher, sets the colour.
 */
@Composable
fun GradeText(content: String, color: Int?, modifier: Modifier = Modifier, small: Boolean = false, tint: Color? = null) {
    val scheme = MaterialTheme.colorScheme
    val shown = tint ?: color?.let { readableOn(gradeColor(it), scheme.surfaceContainerHigh, scheme.onSurface) } ?: scheme.onSurface
    Text(
        text = content,
        color = shown,
        style = if (small) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = if (small) modifier else modifier.widthIn(max = MaxGradeWidth),
    )
}

private val UnreadDotSize = 6.dp

/**
 * A small red dot at the top end of a full row, one dot-size in from the corner and drawn over the content.
 * It sits on the row's padding, not outside it, so it is for content that fills a row. For short text such as
 * a grade chip use [unreadDotBeyondEnd], which keeps clear of the characters.
 */
@Composable
fun Modifier.unreadDot(visible: Boolean): Modifier {
    if (!visible) return this
    val color = LocalAppTokens.current.unreadDot
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return drawWithContent {
        drawContent()
        val inset = UnreadDotSize.toPx()
        drawCircle(color, radius = inset / 2, center = Offset(if (rtl) inset else size.width - inset, inset))
    }
}

/**
 * A small red dot just past the end edge of short text, level with its top, so it never covers a character.
 * It draws outside the modifier's bounds, so the neighbour on that side needs a gap of a dot-size or more.
 */
@Composable
fun Modifier.unreadDotBeyondEnd(visible: Boolean): Modifier {
    if (!visible) return this
    val color = LocalAppTokens.current.unreadDot
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return drawWithContent {
        drawContent()
        val radius = UnreadDotSize.toPx() / 2
        drawCircle(color, radius = radius, center = Offset(if (rtl) -radius else size.width + radius, radius))
    }
}
