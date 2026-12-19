package io.github.expressivevulcan.ui.journal

import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.StyleSpan
import android.text.style.URLSpan
import android.text.style.UnderlineSpan
import android.widget.Toast
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.core.text.HtmlCompat
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.JournalEntry
import java.net.URI

private val markup = Regex("""</?[a-zA-Z][^>]*>""")
private val hidden = Regex("""(?is)<(script|style|head)\b[^>]*>.*?</\1\s*>""")
private val image = Regex("""(?i)<img\b[^>]*>""")
private val rowBreak = Regex("""(?i)</tr\s*>""")
private val cellBreak = Regex("""(?i)</t[dh]\s*>""")
private val plainUrl = Regex("""https://[^\s<>"]+""")

internal fun safeLink(link: String): Boolean = runCatching {
    val uri = URI(link)
    uri.scheme.equals("https", true) && uri.host != null && uri.userInfo == null
}.getOrDefault(false)

// Parse into text and spans only. No WebView, external images, or sender-supplied foreground colors.
private fun parsedBody(body: String): CharSequence {
    if (!markup.containsMatchIn(body)) return body
    val html = body.replace(hidden, "").replace(image, "").replace(cellBreak, "  ").replace(rowBreak, "<br>")
    return HtmlCompat.fromHtml(html, HtmlCompat.FROM_HTML_MODE_COMPACT).trimEnd()
}

internal fun plainMessage(body: String): String = parsedBody(body).toString()

private fun CharSequence.styled(prefix: String = ""): StyledBody {
    val text = prefix + this
    if (this !is Spanned) return StyledBody(text)
    val formats = ByteArray(text.length)
    for (span in getSpans(0, length, Any::class.java)) {
        val bits = when (span) {
            is StyleSpan -> when (span.style) {
                Typeface.BOLD -> Emphasis.Bold.bit
                Typeface.ITALIC -> Emphasis.Italic.bit
                Typeface.BOLD_ITALIC -> Emphasis.Bold.bit or Emphasis.Italic.bit
                else -> continue
            }
            is UnderlineSpan -> Emphasis.Underline.bit
            else -> continue
        }
        for (i in getSpanStart(span) until getSpanEnd(span)) {
            val index = i + prefix.length
            formats[index] = (formats[index].toInt() or bits).toByte()
        }
    }
    return StyledBody(text, formats)
}

internal fun forwardBody(names: String, body: String): String {
    val parsed = parsedBody(body)
    val prefix = "\n\n$names\n"
    if (parsed !is Spanned) return parsed.styled(prefix).encode()
    // The editor only stores emphasis. Show the destination beside its label so it can be
    // reviewed and edited before sending. Work backwards to keep the original offsets valid.
    val editable = SpannableStringBuilder(parsed)
    for (span in parsed.getSpans(0, parsed.length, URLSpan::class.java).sortedByDescending(parsed::getSpanEnd)) {
        val start = parsed.getSpanStart(span)
        val end = parsed.getSpanEnd(span)
        if (start < 0 || start >= end || !safeLink(span.url)) continue
        val label = parsed.subSequence(start, end).toString().trim()
        if (label.isNotEmpty() && label != span.url) editable.insert(end, " (" + span.url + ")")
    }
    return editable.styled(prefix).encode()
}

internal fun StyledBody.annotated() = buildAnnotatedString {
    append(text)
    forEachRun { start, end, bits ->
        if (bits != 0) addStyle(
            SpanStyle(
                fontWeight = if (bits and Emphasis.Bold.bit != 0) FontWeight.Bold else null,
                fontStyle = if (bits and Emphasis.Italic.bit != 0) FontStyle.Italic else null,
                textDecoration = if (bits and Emphasis.Underline.bit != 0) TextDecoration.Underline else null,
            ), start, end,
        )
    }
}

@Composable
private fun rememberOpenLink(): (String) -> Unit {
    val handler = LocalUriHandler.current
    val context = LocalContext.current
    return remember(handler, context) {
        { link ->
            try {
                handler.openUri(link)
            } catch (_: IllegalArgumentException) {
                Toast.makeText(context, R.string.journal_link_error, Toast.LENGTH_SHORT).show()
            }
        }
    }
}

@Composable
internal fun WebLink(title: String, link: String, attachment: Boolean = false) {
    val open = rememberOpenLink()
    OutlinedButton(onClick = { open(link) }) {
        if (attachment) {
            Icon(painterResource(R.drawable.ic_attach_file), null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(title.ifBlank { URI(link).host })
    }
}

@Composable
internal fun EntryBody(row: JournalEntry) {
    val open = rememberOpenLink()
    val color = MaterialTheme.colorScheme.primary
    val content = remember(row.body, color, open) {
        val parsed = parsedBody(row.body)
        val links = TextLinkStyles(SpanStyle(color = color, textDecoration = TextDecoration.Underline))
        buildAnnotatedString {
            append(parsed.styled().annotated())
            fun link(url: String, start: Int, end: Int) {
                if (start < end && safeLink(url)) {
                    addLink(LinkAnnotation.Url(url, links) { open(url) }, start, end)
                }
            }
            if (parsed is Spanned) for (span in parsed.getSpans(0, parsed.length, URLSpan::class.java)) {
                link(span.url, parsed.getSpanStart(span), parsed.getSpanEnd(span))
            }
            for (match in plainUrl.findAll(parsed)) {
                val url = match.value.trimEnd('.', ',', ')')
                val start = match.range.first
                val end = start + url.length
                if (parsed !is Spanned || parsed.getSpans(start, end, URLSpan::class.java).isEmpty()) link(url, start, end)
            }
        }
    }
    if (content.isNotBlank()) SelectionContainer { Text(content, style = MaterialTheme.typography.bodyLarge) }
    row.attachments.filter { safeLink(it.link) }.forEach { WebLink(it.name, it.link, attachment = true) }
}
