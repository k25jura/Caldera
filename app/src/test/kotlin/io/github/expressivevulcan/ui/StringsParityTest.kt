package io.github.expressivevulcan.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class StringsParityTest {

    private val specifier = Regex("%(\\d+\\$)?[sd]|%%")

    private fun strings(folder: String): Map<String, String> {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File("src/main/res/$folder/strings.xml"))
        val nodes = document.getElementsByTagName("string")
        return (0 until nodes.length)
            .map { nodes.item(it) as Element }
            .filter { it.getAttribute("translatable") != "false" }
            .associate { it.getAttribute("name") to it.textContent }
    }

    private fun assertMatchesEnglish(folder: String) {
        val english = strings("values")
        val translated = strings(folder)

        assertEquals("Keys differ in $folder", english.keys.sorted(), translated.keys.sorted())
        english.forEach { (key, text) ->
            assertEquals(
                "Format specifiers differ for $key in $folder",
                specifier.findAll(text).map { it.value }.toList().sorted(),
                specifier.findAll(translated.getValue(key)).map { it.value }.toList().sorted(),
            )
        }
    }

    @Test
    fun `polish matches english`() = assertMatchesEnglish("values-pl")

    @Test
    fun `ukrainian matches english`() = assertMatchesEnglish("values-uk")
}
