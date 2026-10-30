package io.github.expressivevulcan.hebe

import io.github.expressivevulcan.hebe.auth.DeviceKey
import io.github.expressivevulcan.hebe.auth.SigningInterceptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.coroutines.executeAsync
import java.text.Normalizer
import java.time.Clock
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

/**
 * Talks to VULCAN's mobile ("hebe") API as the device identified by [key]. Requests are signed by
 * an interceptor, so nothing here touches the key beyond announcing it at registration.
 */
class HebeClient(
    private val key: DeviceKey,
    private val deviceModel: String,
    httpClient: OkHttpClient = OkHttpClient(),
    private val routingRulesUrl: String = HebeProtocol.ROUTING_RULES_URL,
    private val clock: Clock = Clock.systemDefaultZone(),
) {

    private val publicClient = httpClient
    private val signedClient = httpClient.newBuilder()
        .addInterceptor(SigningInterceptor(key, deviceModel, clock))
        .build()

    /** Pairs [key] with the account behind a one-time [token]. Reuse of a token fails on the server. */
    suspend fun register(token: String, pin: String, symbol: String): Registration {
        val normalizedToken = token.trim().uppercase(Locale.ROOT)
        val prefix = normalizedToken.take(HebeProtocol.TOKEN_PREFIX_LENGTH)
        if (normalizedToken.length <= HebeProtocol.TOKEN_PREFIX_LENGTH) throw UnknownTokenPrefixException(prefix)

        val normalizedSymbol = normalizeSymbol(symbol)
        require(normalizedSymbol.isNotEmpty()) { "Symbol is blank" }

        val tenantUrl = "${routeFor(prefix)}/$normalizedSymbol"
        val request = Request.Builder()
            .url("$tenantUrl/${HebeProtocol.REGISTER_PATH}")
            .post(
                json.encodeToString(
                    ApiRequest.serializer(RegisterRequest.serializer()),
                    apiRequest(
                        RegisterRequest(
                            os = HebeProtocol.DEVICE_OS,
                            certificate = key.certificate,
                            certificateType = HebeProtocol.CERTIFICATE_TYPE,
                            deviceModel = deviceModel,
                            selfIdentifier = UUID.randomUUID().toString(),
                            certificateThumbprint = key.fingerprint,
                            securityToken = normalizedToken,
                            pin = pin.trim(),
                        ),
                    ),
                ).toRequestBody(HebeProtocol.JSON_CONTENT_TYPE.toMediaType()),
            )
            .build()

        val body = try {
            execute(request)
        } catch (e: HebeApiException) {
            val unknownTenant = HebeProtocol.UNKNOWN_TENANT_ERRORS.any { it in e.serverMessage }
            throw if (e.reason == HebeApiException.Reason.InternalServerError && unknownTenant) {
                UnknownSymbolException(normalizedSymbol)
            } else {
                e
            }
        }
        val response = decodeEnvelope(body, RegisterResponse.serializer())
        return Registration(response.restUrl?.trim()?.trimEnd('/')?.ifEmpty { null } ?: tenantUrl)
    }

    suspend fun accounts(tenantUrl: String): List<Account> {
        val url = "${tenantUrl.trimEnd('/')}/${HebeProtocol.ACCOUNTS_PATH}".toHttpUrl().newBuilder()
            .addQueryParameter("mode", HebeProtocol.ACCOUNTS_MODE)
            .build()
        return decodeEnvelope(execute(Request.Builder().url(url).build()), ListSerializer(Account.serializer()))
    }

    /** Returns the untouched response for [account]'s current period, or its last one between terms. */
    suspend fun gradesRawJson(account: Account): String {
        val period = account.periods.firstOrNull { it.current } ?: account.periods.lastOrNull()
        requireNotNull(period) { "Account has no periods" }

        val url = "${apiRoot(account.unit)}/${HebeProtocol.GRADES_PATH}".toHttpUrl().newBuilder()
            .addQueryParameter("unitId", account.unit.id.toString())
            .addQueryParameter("pupilId", account.pupil.id.toString())
            .addQueryParameter("periodId", period.id.toString())
            .addQueryParameter("lastSyncDate", HebeProtocol.FIRST_SYNC_DATE)
            .addQueryParameter("lastId", HebeProtocol.FIRST_ID.toString())
            .addQueryParameter("pageSize", HebeProtocol.PAGE_SIZE.toString())
            .build()
        return execute(Request.Builder().url(url).header("vHint", account.pupil.id.toString()).build())
    }

    private suspend fun routeFor(prefix: String): String {
        val request = Request.Builder().url(routingRulesUrl).build()
        val rules = publicClient.newCall(request).executeAsync().use { response ->
            if (!response.isSuccessful) throw HebeHttpException(response.code)
            withContext(Dispatchers.IO) { response.body.string() }
        }
        return rules.lineSequence()
            .map(String::trim)
            .firstOrNull { it.substringBefore(",") == prefix }
            ?.substringAfter(",")
            ?.trimEnd('/')
            ?: throw UnknownTokenPrefixException(prefix)
    }

    /** Sends a signed request and returns its body once both HTTP and `Status` say it succeeded. */
    private suspend fun execute(request: Request): String {
        val (httpCode, body) = signedClient.newCall(request).executeAsync().use { response ->
            response.code to withContext(Dispatchers.IO) { response.body.string() }
        }
        val succeeded = httpCode in 200..299

        // An HTTP 500 can still carry a JSON Status, and that is the better explanation of the two.
        val status = try {
            decode(body, ApiStatusResponse.serializer()).status
        } catch (e: HebeMalformedResponseException) {
            throw if (succeeded) e else HebeHttpException(httpCode)
        }
        if (status.code != 0) throw HebeApiException(status.code, status.message)
        if (!succeeded) throw HebeHttpException(httpCode)
        return body
    }

    private fun <T> decodeEnvelope(body: String, serializer: KSerializer<T>): T =
        decode(body, ApiEnvelope.serializer(serializer)).envelope
            ?: throw HebeMalformedResponseException("Successful response without an envelope")

    private fun <T> decode(body: String, serializer: KSerializer<T>): T = try {
        json.decodeFromString(serializer, body)
    } catch (e: SerializationException) {
        throw HebeMalformedResponseException("Response is not the expected JSON", e)
    }

    private fun <T> apiRequest(envelope: T) = ApiRequest(
        appName = HebeProtocol.APP_NAME,
        appVersion = HebeProtocol.APP_VERSION,
        notificationToken = "",
        api = HebeProtocol.API_VERSION,
        requestId = UUID.randomUUID().toString(),
        timestamp = clock.instant().epochSecond,
        timestampFormatted = TIMESTAMP_FORMAT.format(LocalDateTime.now(clock)),
        envelope = envelope,
    )

    private fun apiRoot(unit: SchoolUnit): String {
        val url = unit.restUrl.trim().trimEnd('/')
        return if (url.endsWith("/api")) url else "$url/api"
    }

    // Same folding as wulkanowy/sdk getNormalizedSymbol: ł has no decomposition, so it goes by hand.
    private fun normalizeSymbol(symbol: String): String =
        Normalizer.normalize(symbol.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace("ł", "l")
            .replace(Regex("[^a-z0-9]"), "")

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
        val TIMESTAMP_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT)
    }
}
