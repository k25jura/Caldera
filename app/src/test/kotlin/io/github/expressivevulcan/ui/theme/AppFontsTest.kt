package io.github.expressivevulcan.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class AppFontsTest {

    @Test
    fun `ukrainian uses the font with cyrillic`() {
        assertEquals(AppFont.Cyrillic, appFontFor("uk"))
        assertEquals(AppFont.Cyrillic, appFontFor("uk-UA"))
    }

    @Test
    fun `every other language uses the latin font`() {
        assertEquals(AppFont.Latin, appFontFor("en"))
        assertEquals(AppFont.Latin, appFontFor("pl"))
        assertEquals(AppFont.Latin, appFontFor("de"))
        assertEquals(AppFont.Latin, appFontFor(""))
    }
}
