package io.github.expressivevulcan.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class BannerCopyTest {

    // The banner is one line, so anything longer loses the instruction at the end of the sentence.
    private val maxBannerLength = 46
    private val fullLineFailures = listOf("failure_network", "failure_server_busy", "failure_not_paired", "failure_unsupported")

    private fun strings(folder: String): Map<String, String> {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File("src/main/res/$folder/strings.xml"))
        val nodes = document.getElementsByTagName("string")
        return (0 until nodes.length).map { nodes.item(it) as Element }.associate { it.getAttribute("name") to it.textContent }
    }

    @Test
    fun `failure banners fit on their line in every language`() {
        listOf("values", "values-pl", "values-uk").forEach { folder ->
            val all = strings(folder)
            fullLineFailures.forEach { key ->
                val text = all.getValue(key)
                assertTrue("$folder/$key is ${text.length} long: $text", text.length <= maxBannerLength)
            }
        }
    }

    @Test
    fun `about lists what the app actually ships`() {
        val licences = File("src/main/res/raw/font_license.txt").readText()

        listOf("SIL Open Font License", "Apache License", "Material Symbols", "Haze", "OkHttp", "AndroidX", "Kotlin").forEach {
            assertTrue("Licences do not mention $it", it in licences)
        }
    }
}
