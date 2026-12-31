package io.github.expressivevulcan.hebe

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.SocketEffect.CloseSocket
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

class HebeClientTest {

    private val server = MockWebServer()
    private val key = newSoftwareKey()
    private lateinit var client: HebeClient

    private val account = Account(
        unit = SchoolUnit(id = 12, symbol = "000123", restUrl = "https://ignored.example/powiat/000123/api"),
        pupil = Pupil(id = 777),
        periods = listOf(
            Period(id = 40, current = false),
            Period(id = 41, current = true),
            Period(id = 42, current = false),
        ),
    )

    @Before
    fun start() {
        server.start()
        client = HebeClient(
            key = key,
            deviceModel = "Pixel 8 Pro",
            httpClient = OkHttpClient(),
            routingRulesUrl = server.url("/UonetPlusMobile/RoutingRules.txt").toString(),
        )
    }

    @After
    fun stop() = server.close()

    private fun enqueueRoutingRules() = server.enqueue(
        MockResponse.Builder()
            .body("TA1,https://uonetplus-komunikacja.umt.tarnow.pl\r\n3S1,${server.url("/").toString().trimEnd('/')}\r\n")
            .build(),
    )

    private fun enqueueStatus(code: Int, message: String) = server.enqueue(
        MockResponse.Builder()
            .body("""{"Envelope":null,"Status":{"Code":$code,"Message":"$message"},"RequestId":"r"}""")
            .build(),
    )

    private fun enqueueRegistered(restUrl: String?) = server.enqueue(
        MockResponse.Builder()
            .body(
                """{"Envelope":{"LoginId":5,"RestURL":${restUrl?.let { "\"$it\"" }},"UserLogin":"jan","UserName":"Jan K"},""" +
                    """"Status":{"Code":0,"Message":"OK"},"EnvelopeType":"AccountPayload","RequestId":"r"}""",
            )
            .build(),
    )

    @Test
    fun `register routes by token prefix and sends the enrollment envelope`() = runTest {
        enqueueRoutingRules()
        enqueueRegistered(restUrl = "https://rest.example/powiatwulkanowy/")

        val registration = client.register(token = " 3s1abcd ", pin = " 123456 ", symbol = " PowiatWulkanowy ")

        assertEquals("https://rest.example/powiatwulkanowy", registration.tenantUrl)
        val routing = server.takeRequest()
        assertEquals("/UonetPlusMobile/RoutingRules.txt", routing.target)
        assertNull("The routing lookup is public and must stay unsigned", routing.headers["Signature"])

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/powiatwulkanowy/api/mobile/register/token", request.target)
        assertEquals("application/json; charset=utf-8", request.headers["Content-Type"])

        val body = Json.parseToJsonElement(request.body!!.utf8()).jsonObject
        assertEquals("DzienniczekPlus 2.0", body.getValue("AppName").jsonPrimitive.content)
        assertEquals(1, body.getValue("API").jsonPrimitive.int)
        assertTrue(body.getValue("RequestId").jsonPrimitive.content.isNotBlank())

        val envelope = body.getValue("Envelope").jsonObject
        assertEquals("3S1ABCD", envelope.getValue("SecurityToken").jsonPrimitive.content)
        assertEquals("123456", envelope.getValue("PIN").jsonPrimitive.content)
        assertEquals("RSA_PEM", envelope.getValue("CertificateType").jsonPrimitive.content)
        assertEquals(key.certificate, envelope.getValue("Certificate").jsonPrimitive.content)
        assertEquals(key.fingerprint, envelope.getValue("CertificateThumbprint").jsonPrimitive.content)
        assertEquals("Android", envelope.getValue("OS").jsonPrimitive.content)
        assertEquals("Pixel 8 Pro", envelope.getValue("DeviceModel").jsonPrimitive.content)
        assertTrue(envelope.getValue("SelfIdentifier").jsonPrimitive.content.isNotBlank())
    }

    @Test
    fun `register falls back to the routed url when the server omits RestURL`() = runTest {
        enqueueRoutingRules()
        enqueueRegistered(restUrl = null)

        val registration = client.register(token = "3S1ABCD", pin = "1", symbol = "powiat")

        assertEquals(server.url("/powiat").toString(), registration.tenantUrl)
    }

    @Test
    fun `symbol is normalised for the url the way the portal shows it`() = runTest {
        enqueueRoutingRules()
        enqueueRegistered(restUrl = null)

        client.register(token = "3S1ABCD", pin = "1", symbol = " Gmina Łódź ")

        server.takeRequest()
        assertEquals("/gminalodz/api/mobile/register/token", server.takeRequest().target)
    }

    @Test
    fun `an unknown token prefix fails without echoing the token`() = runTest {
        enqueueRoutingRules()

        val error = runCatching { client.register(token = "ZZ9SECRET", pin = "1", symbol = "powiat") }.exceptionOrNull()

        assertTrue(error is UnknownTokenPrefixException)
        assertEquals("ZZ9", (error as UnknownTokenPrefixException).prefix)
        assertFalse("SECRET" in error.message.orEmpty())
    }

    @Test
    fun `a token too short to carry a prefix is rejected before any network call`() = runTest {
        val error = runCatching { client.register(token = "3S", pin = "1", symbol = "powiat") }.exceptionOrNull()

        assertTrue(error is UnknownTokenPrefixException)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `wrong pin surfaces as a typed api error`() = runTest {
        enqueueRoutingRules()
        enqueueStatus(203, "Niepoprawny PIN")

        val error = runCatching { client.register(token = "3S1ABCD", pin = "9", symbol = "powiat") }.exceptionOrNull()

        assertEquals(HebeApiException.Reason.WrongPin, (error as HebeApiException).reason)
        assertEquals(203, error.code)
        assertEquals("Niepoprawny PIN", error.serverMessage)
    }

    @Test
    fun `an unrecognised status code stays an api error with its code`() = runTest {
        enqueueStatus(999, "Nowy błąd")

        val error = runCatching { client.accounts("${server.url("/powiat")}") }.exceptionOrNull()

        assertEquals(HebeApiException.Reason.Unknown, (error as HebeApiException).reason)
        assertEquals(999, error.code)
    }

    // The three tests below replay responses captured from lekcjaplus.vulcan.net.pl on 2026-10-30.

    @Test
    fun `a tenant the server does not know is reported as a bad symbol`() = runTest {
        enqueueRoutingRules()
        server.enqueue(
            MockResponse.Builder()
                .code(500)
                .addHeader("Content-Type", "application/json; charset=utf-8")
                .body(
                    """{"EnvelopeType":"Object","Envelope":null,"Status":{"Code":-1,""" +
                        """"Message":"Internal Server Error (TransactionException)"},"RequestId":"r"}""",
                )
                .build(),
        )

        val error = runCatching { client.register(token = "3S1ABCD", pin = "1", symbol = "nieznany") }.exceptionOrNull()

        assertEquals("nieznany", (error as UnknownSymbolException).symbol)
    }

    @Test
    fun `a tenant closed to this app is told apart from bad credentials`() = runTest {
        enqueueRoutingRules()
        enqueueStatus(110, "Konto nie ma dostępu do aplikacji, powód:: AppUnsupported")

        val error = runCatching { client.register(token = "3S1ABCD", pin = "1", symbol = "powiat") }.exceptionOrNull()

        assertEquals(HebeApiException.Reason.AppUnsupported, (error as HebeApiException).reason)
    }

    @Test
    fun `an unregistered key is reported as a missing certificate`() = runTest {
        enqueueStatus(108, "Nie odnaleziono certyfikatu 4e3de9a682444f1e85b89fac453979ac")

        val error = runCatching { client.accounts(server.url("/powiat").toString()) }.exceptionOrNull()

        assertEquals(HebeApiException.Reason.CertificateNotFound, (error as HebeApiException).reason)
    }

    @Test
    fun `a server error unrelated to the tenant is not mistaken for a bad symbol`() = runTest {
        enqueueRoutingRules()
        server.enqueue(
            MockResponse.Builder().code(500)
                .body("""{"Envelope":null,"Status":{"Code":-1,"Message":"Internal Server Error (TimeoutException)"}}""")
                .build(),
        )

        val error = runCatching { client.register(token = "3S1ABCD", pin = "1", symbol = "powiat") }.exceptionOrNull()

        assertEquals(HebeApiException.Reason.InternalServerError, (error as HebeApiException).reason)
    }

    @Test
    fun `accounts are fetched from the tenant with mode 2 and tolerate extra fields`() = runTest {
        server.enqueue(
            MockResponse.Builder()
                .body(
                    """{"Envelope":[{"TopLevelPartition":"powiat","Partition":"powiat-000123",
                       "Unit":{"Id":12,"Symbol":"000123","RestURL":"https://rest.example/powiat/000123/api","Name":"SP 1"},
                       "ConstituentUnit":{"Id":3,"Name":"SP 1"},
                       "Pupil":{"Id":777,"LoginId":5,"FirstName":"Jan","Surname":"K","Sex":true},
                       "Periods":[{"Id":41,"Level":1,"Number":1,"Current":true,"Last":false,"StartAt":"2026-09-01"}],
                       "Journal":{"Id":1}}],
                       "Status":{"Code":0,"Message":"OK"},"RequestId":"r"}""",
                )
                .build(),
        )

        val accounts = client.accounts("${server.url("/powiat")}/")

        assertEquals("/powiat/api/mobile/register/hebe?mode=2", server.takeRequest().target)
        assertEquals("https://rest.example/powiat/000123/api", accounts.single().unit.restUrl)
        assertEquals(777, accounts.single().pupil.id)
        assertEquals(41, accounts.single().periods.single().id)
    }

    @Test
    fun `an account missing its pupil id is a malformed response, not a default`() = runTest {
        server.enqueue(
            MockResponse.Builder()
                .body("""{"Envelope":[{"Unit":{"Id":1,"Symbol":"a"},"Pupil":{},"Periods":[]}],"Status":{"Code":0,"Message":"OK"}}""")
                .build(),
        )

        val error = runCatching { client.accounts(server.url("/powiat").toString()) }.exceptionOrNull()

        assertTrue(error is HebeMalformedResponseException)
    }

    @Test
    fun `grades request targets the unit rest url for the current period and returns raw json`() = runTest {
        val raw = """{"Envelope":[{"Id":1,"Content":"5+"}],"Status":{"Code":0,"Message":"OK"},"RequestId":"r"}"""
        server.enqueue(MockResponse.Builder().body(raw).build())
        val unitUrl = "${server.url("/powiat/000123/api")}/"

        val json = client.gradesRawJson(account.copy(unit = account.unit.copy(restUrl = unitUrl)))

        assertEquals(raw, json)
        val request = server.takeRequest()
        assertEquals("777", request.headers["vHint"])
        assertEquals(
            "/powiat/000123/api/mobile/grade/byPupil?unitId=12&pupilId=777&periodId=41" +
                "&lastSyncDate=1970-01-01%2001%3A00%3A00&lastId=-2147483648&pageSize=500",
            request.target,
        )
    }

    @Test
    fun `a unit rest url without the api suffix still reaches the api`() = runTest {
        server.enqueue(MockResponse.Builder().body("""{"Status":{"Code":0,"Message":"OK"}}""").build())
        val unitUrl = server.url("/powiat/000123").toString()

        client.gradesRawJson(account.copy(unit = account.unit.copy(restUrl = unitUrl)))

        assertTrue(server.takeRequest().target.startsWith("/powiat/000123/api/mobile/grade/byPupil?"))
    }

    @Test
    fun `outside any current period the last period is used`() = runTest {
        server.enqueue(MockResponse.Builder().body("""{"Status":{"Code":0,"Message":"OK"}}""").build())
        val noneCurrent = account.copy(
            unit = account.unit.copy(restUrl = server.url("/powiat/000123/api").toString()),
            periods = listOf(Period(id = 40, current = false), Period(id = 42, current = false)),
        )

        client.gradesRawJson(noneCurrent)

        assertTrue("periodId=42" in server.takeRequest().target)
    }

    @Test
    fun `registerIsSentOnceWhenTheConnectionDrops`() = runTest {
        enqueueRoutingRules()
        server.enqueue(MockResponse.Builder().onRequestBody(CloseSocket()).build())
        // What a retry would be answered with, so an unfixed client shows up as a count rather than a hang.
        enqueueRegistered(restUrl = null)

        val error = runCatching { client.register(token = "3S1ABCD", pin = "123456", symbol = "powiatwulkanowy") }.exceptionOrNull()

        // The routing rules plus one registration: a single-use token is never sent twice.
        assertEquals(2, server.requestCount)
        assertTrue(error is IOException)
    }

    @Test
    fun `an http failure carries its status code`() = runTest {
        server.enqueue(MockResponse.Builder().code(503).body("busy").build())

        val error = runCatching { client.gradesRawJson(accountOnServer()) }.exceptionOrNull()

        assertEquals(503, (error as HebeHttpException).code)
    }

    @Test
    fun `an html page answered with 200 is malformed rather than empty`() = runTest {
        server.enqueue(MockResponse.Builder().body("<!DOCTYPE html><html><body>Przerwa techniczna</body></html>").build())

        val error = runCatching { client.gradesRawJson(accountOnServer()) }.exceptionOrNull()

        assertTrue(error is HebeMalformedResponseException)
    }

    @Test
    fun `an account without periods cannot request grades`() = runTest {
        assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking { client.gradesRawJson(account.copy(periods = emptyList())) }
        }
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `mail uses the supplied mailbox and preserves reply addressing`() = runTest {
        val pupil = accountOnServer().copy(mailbox = MailAddress("own", "Jan"))
        server.enqueue(MockResponse.Builder().body("""{"Status":{"Code":0},"Envelope":[{
            "Id":"abc","GlobalKey":"m1","ThreadKey":"t","Sender":{"Name":"Anna","GlobalKey":"staff"},
            "Subject":"Trip","Content":"Monday","SentAt":"2026-10-10 12:31:00","ReadAt":null,
            "Receiver":null,"Attachments":[{"Name":"Map","Link":"https://example.org/map"}]
        }]}""").build())
        val letter = client.messages(pupil, MailFolder.Inbox).single()
        val fetch = server.takeRequest()
        assertTrue(fetch.target.contains("/mobile/messages/received/byBox?box=own&pupilId=777"))
        assertEquals("Map", letter.attachments.single().name)
        assertEquals("12:31", letter.sent?.toLocalTime().toString())

        enqueueStatus(0, "OK")
        client.send(pupil, listOf(letter.sender), "Re: Trip", "Thanks!", letter.thread)
        val sent = server.takeRequest()
        assertEquals("POST", sent.method)
        assertEquals("/powiat/000123/api/mobile/messages", sent.target)
        assertEquals("777", sent.headers["vHint"])
        assertTrue(!sent.headers["Signature"].isNullOrBlank())
        val body = Json.parseToJsonElement(sent.body!!.utf8()).jsonObject.getValue("Envelope").jsonObject
        assertEquals("own", body.getValue("Sender").jsonObject.getValue("GlobalKey").jsonPrimitive.content)
        assertEquals("staff", body.getValue("Receiver").jsonArray.single().jsonObject.getValue("GlobalKey").jsonPrimitive.content)
        assertEquals("t", body.getValue("ThreadKey").jsonPrimitive.content)
        enqueueStatus(0, "OK")
        client.markMessageRead(pupil, letter.key)
        val read = server.takeRequest()
        assertTrue(read.target.endsWith("/mobile/messages/status"))
        assertTrue(read.body!!.utf8().contains("\"Status\":1"))

        enqueueStatus(0, "OK")
        client.moveMessageToTrash(pupil, letter.key)
        val move = server.takeRequest()
        assertEquals("POST", move.method)
        assertTrue(move.target.endsWith("/mobile/messages/status"))
        val status = Json.parseToJsonElement(move.body!!.utf8()).jsonObject.getValue("Envelope").jsonObject
        assertEquals("own", status.getValue("BoxKey").jsonPrimitive.content)
        assertEquals("m1", status.getValue("MessageKey").jsonPrimitive.content)
        assertEquals("2", status.getValue("Status").jsonPrimitive.content)

        enqueueStatus(0, "OK")
        val markup = "<b>Thanks</b><br>See you soon."
        client.send(pupil, listOf(letter.sender, MailAddress("staff2", "Jan")), "Trip", markup, null)
        val bulk = Json.parseToJsonElement(server.takeRequest().body!!.utf8()).jsonObject.getValue("Envelope").jsonObject
        assertEquals(2, bulk.getValue("Receiver").jsonArray.size)
        assertEquals(markup, bulk.getValue("Content").jsonPrimitive.content)
    }

    @Test
    fun `justifications require a guardian and use the lesson class and pupil login`() = runTest {
        val pupil = accountOnServer().copy(pupil = Pupil(777, loginId = 92))
        assertTrue(runCatching { client.justify(pupil, 5, "Reason") }.isFailure)
        assertTrue(runCatching { client.justify(pupil.copy(login = Login(92, "Uczen")), 5, "Reason") }.isFailure)
        assertEquals(0, server.requestCount)
        enqueueStatus(0, "OK")
        client.justify(pupil.copy(login = Login(10, "Opiekun")), 5, "Reason")
        val request = server.takeRequest()
        assertTrue(request.target.endsWith("/mobile/presence/justification/lesson"))
        val body = Json.parseToJsonElement(request.body!!.utf8()).jsonObject.getValue("Envelope").jsonObject
        assertEquals(5, body.getValue("LessonClassId").jsonPrimitive.int)
        assertEquals(92, body.getValue("LoginId").jsonPrimitive.int)
        assertEquals(777, body.getValue("PupilId").jsonPrimitive.int)
    }

    @Test
    fun `bulletins request each school service using its own date parameters`() = runTest {
        val date = java.time.LocalDate.of(2026, 9, 1)
        for (kind in Bulletin.entries) {
            server.enqueue(MockResponse.Builder().body("""{"Status":{"Code":0},"Envelope":[{
                "Id":7,"DeadlineAt":"2026-09-11","Subject":{"Name":"Physics","Id":2},"Content":"Motion",
                "CreatedAt":"2026-09-01T07:36:00","DateAt":"2026-09-02","IsAnswerRequired":true,
                "AnswerAt":"2026-09-03T11:24:00"
            }]}""").build())
            val row = client.bulletins(accountOnServer(), kind, date, date.plusDays(14)).single()
            assertEquals(date.plusDays(10), row.deadline)
            assertEquals(date.atTime(7, 36), row.createdAt)
            assertEquals(date.plusDays(2).atTime(11, 24), row.answerAt)
            assertTrue(row.answerRequired)
            val target = server.takeRequest().target
            assertTrue(target.contains("/mobile/${kind.path}?pupilId=777"))
            when (kind) {
                Bulletin.Announcements -> assertTrue(target.contains("view=6"))
                Bulletin.Meetings -> assertTrue(target.contains("from=$date"))
                else -> assertTrue(target.contains("dateFrom=$date&dateTo=2026-09-15"))
            }
        }
    }

    private fun accountOnServer() = account.copy(
        unit = account.unit.copy(restUrl = server.url("/powiat/000123/api").toString()),
    )
}
