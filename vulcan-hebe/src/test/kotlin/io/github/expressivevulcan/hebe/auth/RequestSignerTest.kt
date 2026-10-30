package io.github.expressivevulcan.hebe.auth

import io.github.expressivevulcan.hebe.upstreamVectorKey
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.util.Locale

class RequestSignerTest {

    private val originalLocale = Locale.getDefault()

    @After
    fun restoreLocale() = Locale.setDefault(originalLocale)

    private val vectorPath = "/powiatwulkanowy/123456/api/mobile/register/hebe?lastSyncDate=null"
    private val vectorTime = Instant.parse("2021-02-18T16:36:53Z")

    @Test
    fun `matches upstream known answer for a request with a body`() {
        val headers = upstreamVectorKey().signRequest(vectorPath, "{}".toByteArray(), vectorTime)

        assertEquals("SHA-256=RBNvo1WzZ4oRRq0W9+hknpT7T8If536DEMBg9hyq/4o=", headers.digest)
        assertEquals("api%2fmobile%2fregister%2fhebe%3flastsyncdate%3dnull", headers.canonicalUrl)
        assertEquals("Thu, 18 Feb 2021 16:36:53 GMT", headers.date)
        assertEquals(
            "keyId=\"f81ce3a15e495e06076f82ef2228e320\"," +
                "headers=\"vCanonicalUrl Digest vDate\"," +
                "algorithm=\"sha256withrsa\"," +
                "signature=Base64(SHA256withRSA(JLdhYWv05+f7KTstWsCgt0rU2QQpA+jZM6VaVKFYe0Q4hrKKVq5/ZPB3ttBJ0RwD+MGX2m" +
                "ePkYm3BiLdCOqoZfAyylpHCnnQ4lbFOX45sMogQQoFbhmIQF1ZwVxRKrn/lbrd+VsLsInXWn74CMNIOz55p/WrwV3J+w5g1FpYSRM" +
                "/LVzQMXvcRRXx6WSmfo/qd1H6TH33EVU+fPTw3lhGpAPDl+clZyUDyfWrmxaRvJ/ag2LNdtGVNXDQfyMO7diOJQtqUnWsJoMh5iNF" +
                "Apd9nHgB1Fkmb62aDwGDGtDz65IA7ArdjNW56IXeogQyp+Vv/icap3/ujdQl5zjXssL4Sg==))",
            headers.signature,
        )
    }

    @Test
    fun `matches upstream known answer for a request without a body`() {
        val headers = upstreamVectorKey().signRequest(vectorPath, null, vectorTime)

        assertNull(headers.digest)
        assertEquals(
            "keyId=\"f81ce3a15e495e06076f82ef2228e320\"," +
                "headers=\"vCanonicalUrl vDate\"," +
                "algorithm=\"sha256withrsa\"," +
                "signature=Base64(SHA256withRSA(HF8AbXOjH8CBu+xfviwSXz46GwuRDQL47Bb6rIumdEZ0l6sUF7oMakhFVPBc3G43sNSSIZ" +
                "sxTgdBu0GB+66OHj1ce6/E5WTUi01/chs22mqTFfGbkqQ2eebmmSciW1qGiYy/0IfwidTVJXJa4EYWjsM3538WMvaeoOuqAKOwrOGg" +
                "QG0qmuR8ZUKIit3R0BbQTTBlV5jX2MVTmTTo2Knx5q9Hz5PTPdyzuKYGD5mXRhx42WK6EzSzxzbdY8+s3esCCEEAeXQS+Bps0nF+h8" +
                "xFXwc+QHgPjlGVX2HE/EEw+Kp6AW3ub8QjvbvO+mkNU/JaFQBOvRvCy0heMjOTt66QxA==))",
            headers.signature,
        )
    }

    @Test
    fun `date stays english, 24 hour and zero padded on a polish device`() {
        Locale.setDefault(Locale.forLanguageTag("pl-PL"))

        val headers = upstreamVectorKey().signRequest(vectorPath, null, Instant.parse("2021-02-05T16:03:09Z"))

        assertEquals("Fri, 05 Feb 2021 16:03:09 GMT", headers.date)
    }

    @Test
    fun `canonical url lowercases independently of the device locale`() {
        Locale.setDefault(Locale.forLanguageTag("tr-TR"))

        val headers = upstreamVectorKey().signRequest("/x/api/mobile/Info", null, vectorTime)

        assertEquals("api%2fmobile%2finfo", headers.canonicalUrl)
    }

    @Test
    fun `canonical url percent encodes a space the way iris and hebece do`() {
        val headers = upstreamVectorKey().signRequest("/x/api/mobile/a b", null, vectorTime)

        assertEquals("api%2fmobile%2fa%20b", headers.canonicalUrl)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `refuses to sign a path outside the mobile api`() {
        upstreamVectorKey().signRequest("/UonetPlusMobile/RoutingRules.txt", null, vectorTime)
    }
}
