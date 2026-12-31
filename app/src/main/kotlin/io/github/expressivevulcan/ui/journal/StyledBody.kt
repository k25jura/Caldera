package io.github.expressivevulcan.ui.journal

import androidx.compose.ui.text.TextRange
import io.github.expressivevulcan.R

internal enum class Emphasis(val bit: Int, val tag: String, val label: Int, val icon: Int) {
    Bold(1, "b", R.string.journal_bold, R.drawable.ic_format_bold),
    Italic(2, "i", R.string.journal_italic, R.drawable.ic_format_italic),
    Underline(4, "u", R.string.journal_underline, R.drawable.ic_format_underlined),
}

/**
 * The editor always works in the IME's UTF-16 offsets. Markup exists only at the storage
 * boundary. Each code unit can have any combination of the three supported formats.
 */
internal class StyledBody(val text: String, private val styles: ByteArray = ByteArray(text.length)) {
    fun style(selection: TextRange): Int {
        if (selection.collapsed) {
            val index = if (selection.start > 0) selection.start - 1 else 0
            return styles.getOrNull(index)?.toInt() ?: 0
        }
        var common = styles[selection.min].toInt()
        for (i in selection.min + 1 until selection.max) common = common and styles[i].toInt()
        return common
    }

    fun toggle(range: TextRange, format: Emphasis): StyledBody {
        val remove = style(range) and format.bit != 0
        val copy = styles.copyOf()
        for (i in range.min until range.max) {
            val bits = styles[i].toInt()
            copy[i] = (if (remove) bits and format.bit.inv() else bits or format.bit).toByte()
        }
        return StyledBody(text, copy)
    }

    fun edit(value: String, before: TextRange, after: TextRange, typing: Int): StyledBody {
        if (text == value && before.collapsed) return this
        // Anchor identical repeated letters to the caret. IMEs can also replace a whole word.
        val limit = minOf(text.length, value.length, before.min, after.min)
        var prefix = 0
        while (prefix < limit && text[prefix] == value[prefix]) prefix++
        var suffix = 0
        val tail = minOf(text.length - before.max, value.length - after.max)
        while (suffix < tail && text[text.lastIndex - suffix] == value[value.lastIndex - suffix]) suffix++
        val next = ByteArray(value.length)
        styles.copyInto(next, endIndex = prefix)
        next.fill(typing.toByte(), prefix, value.length - suffix)
        styles.copyInto(next, value.length - suffix, styles.size - suffix)
        return StyledBody(value, next)
    }

    fun forEachRun(block: (start: Int, end: Int, bits: Int) -> Unit) {
        var start = 0
        while (start < styles.size) {
            var end = start + 1
            while (end < styles.size && styles[end] == styles[start]) end++
            block(start, end, styles[start].toInt())
            start = end
        }
    }

    /** Plain messages stay plain. Literal tags in typed text are always escaped. */
    fun encode(): String {
        if ('<' !in text && styles.all { it.toInt() == 0 }) return text
        return buildString {
            append("<div>")
            forEachRun { start, end, bits ->
                val formats = Emphasis.entries.filter { bits and it.bit != 0 }
                formats.forEach { append("<${it.tag}>") }
                for (i in start until end) when (val c = text[i]) {
                    '&' -> append("&amp;")
                    '<' -> append("&lt;")
                    '>' -> append("&gt;")
                    '\n' -> append("<br>")
                    else -> append(c)
                }
                formats.asReversed().forEach { append("</${it.tag}>") }
            }
            append("</div>")
        }
    }

    companion object {
        private val token = Regex("</?[biu]>|<br>|&(?:amp|lt|gt);")

        /** Only for drafts written by this editor. Received HTML is parsed by Android. */
        fun draft(value: String): StyledBody {
            if (!value.startsWith("<div>") || !value.endsWith("</div>")) return StyledBody(value)
            val source = value.substring(5, value.length - 6)
            val text = StringBuilder()
            val marks = ByteArray(source.length)
            var style = 0
            var start = 0
            fun add(part: String) {
                val offset = text.length
                text.append(part)
                marks.fill(style.toByte(), offset, text.length)
            }
            for (match in token.findAll(source)) {
                add(source.substring(start, match.range.first))
                when (match.value) {
                    "<br>" -> add("\n")
                    "&amp;" -> add("&")
                    "&lt;" -> add("<")
                    "&gt;" -> add(">")
                    else -> {
                        val bit = Emphasis.entries.first { it.tag == match.value.takeLast(2).take(1) }.bit
                        style = if (match.value[1] == '/') style and bit.inv() else style or bit
                    }
                }
                start = match.range.last + 1
            }
            add(source.substring(start))
            return StyledBody(text.toString(), marks.copyOf(text.length))
        }
    }
}
