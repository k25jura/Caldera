package io.github.expressivevulcan.hebe.auth

import io.github.expressivevulcan.hebe.newSoftwareKey
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.security.MessageDigest
import java.security.Signature
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Base64

class SigningInterceptorTest {

    private val server = MockWebServer()
    private val key = newSoftwareKey()
    private val clock = Clock.fixed(Instant.parse("2026-10-30T07:45:01Z"), ZoneOffset.UTC)
    private val client = OkHttpClient.Builder()
        .addInterceptor(SigningInterceptor(key, deviceModel = "Pixel 8 Pro", clock = clock))
        .build()

    @Before
    fun start() {
        server.start()
        server.enqueue(MockResponse.Builder().body("{}").build())
    }

    @After
    fun stop() = server.close()

    private fun execute(path: String, configure: Request.Builder.() -> Unit = {}): RecordedRequest {
        val request = Request.Builder().url(server.url(path)).apply(configure).build()
        client.newCall(request).execute().close()
        return server.takeRequest()
    }

    private fun signatureOf(request: RecordedRequest): String =
        Regex("""signature=Base64\(SHA256withRSA\((.+)\)\)$""").find(request.headers["Signature"]!!)!!.groupValues[1]

    private fun verifies(signedText: String, signatureBase64: String): Boolean =
        Signature.getInstance("SHA256withRSA").run {
            initVerify(key.publicKey)
            update(signedText.toByteArray())
            verify(Base64.getDecoder().decode(signatureBase64))
        }

    @Test
    fun `digest and signature cover the exact bytes sent for a post`() {
        val json = """{"Note":"zażółć"}"""
        val request = execute("/powiat/api/mobile/register/token") {
            post(json.toRequestBody("application/json; charset=utf-8".toMediaType()))
        }

        val sent = request.body!!.toByteArray()
        assertEquals(json, sent.decodeToString())
        val expectedDigest = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(sent))
        assertEquals("SHA-256=$expectedDigest", request.headers["Digest"])

        val signed = "api%2fmobile%2fregister%2ftoken" + expectedDigest + "Fri, 30 Oct 2026 07:45:01 GMT"
        assertTrue(verifies(signed, signatureOf(request)))
    }

    @Test
    fun `a get carries no digest and signs only url and date`() {
        val request = execute("/powiat/000123/api/mobile/grade/byPupil?pupilId=7&lastSyncDate=1970-01-01%2001:00:00")

        assertNull(request.headers["Digest"])
        assertTrue("vCanonicalUrl vDate" in request.headers["Signature"]!!)
        assertEquals("api%2fmobile%2fgrade%2fbypupil", request.headers["vCanonicalUrl"])
        assertTrue(verifies("api%2fmobile%2fgrade%2fbypupil" + "Fri, 30 Oct 2026 07:45:01 GMT", signatureOf(request)))
    }

    @Test
    fun `identifies the client with the headers the server expects`() {
        val headers = execute("/powiat/api/mobile/heartbeat").headers

        assertEquals("Fri, 30 Oct 2026 07:45:01 GMT", headers["vDate"])
        assertEquals("Android", headers["vOS"])
        assertEquals("1", headers["vAPI"])
        assertEquals("Pixel 8 Pro", headers["vDeviceModel"])
        assertTrue(headers["vVersionCode"]!!.isNotBlank())
        assertTrue(headers["User-Agent"]!!.startsWith("Dart/"))
    }
}
