package io.github.expressivevulcan.ui.journal

import androidx.compose.ui.text.TextRange
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Exercise the platform HTML parser, including the spans that a JVM stub cannot supply. */
@RunWith(AndroidJUnit4::class)
class MessageTextTest {
    @Test
    fun forwardKeepsEmphasisAndExposesEachNamedLinkOnce() {
        val source = """<a href="https://example.org/a?x=1&amp;y=2"><b>Calendar</b></a> and """ +
            """<a href="https://example.org/b">Map</a><br><i>Next Monday</i><br>""" +
            """<a href="https://example.org/c">https://example.org/c</a>"""
        val draft = StyledBody.draft(forwardBody("Anna", source))
        assertEquals(
            "\n\nAnna\nCalendar (https://example.org/a?x=1&y=2) and Map (https://example.org/b)\n" +
                "Next Monday\nhttps://example.org/c",
            draft.text,
        )
        val start = draft.text.indexOf("Calendar")
        val monday = draft.text.indexOf("Next Monday")
        assertEquals(Emphasis.Bold.bit, draft.style(TextRange(start, start + 8)))
        assertEquals(Emphasis.Italic.bit, draft.style(TextRange(monday, monday + 11)))
    }

    @Test
    fun forwardLeavesOutTrackingPixelsScriptsAndUnsafeDestinations() {
        val source = """<head><title>Hidden</title></head><script>hidden</script>""" +
            """<img src="https://example.org/pixel"><a href="javascript:void(0)">One</a> """ +
            """<a href="https://user@example.org">Two</a> <a href="file:///ignored">Three</a>"""
        assertEquals("One Two Three", plainMessage(source))
        assertEquals("\n\nAnna\nOne Two Three", forwardBody("Anna", source))
    }
}
