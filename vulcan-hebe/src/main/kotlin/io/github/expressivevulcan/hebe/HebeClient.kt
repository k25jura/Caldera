package io.github.expressivevulcan.hebe

import io.github.expressivevulcan.hebe.auth.DeviceKey
import io.github.expressivevulcan.hebe.auth.SigningInterceptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.coroutines.executeAsync
import java.text.Normalizer
import java.time.Clock
import java.time.LocalDate
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.put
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

    // A token is single-use, so a registration that dropped mid-flight must reach the caller rather than be resent.
    private val registerClient = signedClient.newBuilder()
        .retryOnConnectionFailure(false)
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
            execute(request, registerClient)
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

    /** Returns the untouched response for [account]'s current period. */
    suspend fun gradesRawJson(account: Account): String {
        val period = requireNotNull(account.currentPeriod) { "Account has no periods" }
        return execute(pupilRequest(account, HebeProtocol.GRADES_PATH, HebeProtocol.FIRST_ID, gradesQuery(account, period)))
    }

    suspend fun grades(account: Account, period: Period): List<RemoteGrade> = fetchAllPages(
        account = account,
        path = HebeProtocol.GRADES_PATH,
        serializer = RemoteGrade.serializer(),
        cursor = RemoteGrade::id,
        rowKey = RemoteGrade::id,
        query = gradesQuery(account, period),
    )

    suspend fun timetable(account: Account, from: LocalDate, to: LocalDate): List<RemoteLesson> = fetchAllPages(
        account = account,
        path = HebeProtocol.TIMETABLE_PATH,
        serializer = RemoteLesson.serializer(),
        cursor = RemoteLesson::id,
        rowKey = { listOf(it.id, it.date, it.timeSlot?.position, it.change?.id ?: it.substitution?.id) },
        query = dateRangeQuery(account, from, to),
    )

    suspend fun timetableChanges(account: Account, from: LocalDate, to: LocalDate): List<RemoteScheduleChange> = fetchAllPages(
        account = account,
        path = HebeProtocol.TIMETABLE_CHANGES_PATH,
        serializer = RemoteScheduleChange.serializer(),
        cursor = RemoteScheduleChange::id,
        rowKey = RemoteScheduleChange::id,
        query = dateRangeQuery(account, from, to),
    )

    suspend fun attendance(account: Account, from: LocalDate, to: LocalDate): List<RemoteAttendance> = fetchAllPages(
        account = account,
        path = HebeProtocol.ATTENDANCE_PATH,
        serializer = RemoteAttendance.serializer(),
        cursor = RemoteAttendance::id,
        rowKey = { it.id to it.date },
        query = dateRangeQuery(account, from, to),
    )

    suspend fun termSummaries(account: Account, period: Period): List<RemoteTermSummary> = fetchAllPages(
        account = account,
        path = HebeProtocol.TERM_SUMMARY_PATH,
        serializer = RemoteTermSummary.serializer(),
        cursor = RemoteTermSummary::id,
        rowKey = RemoteTermSummary::id,
        query = gradesQuery(account, period),
    )

    suspend fun subjectAverages(account: Account, period: Period): List<RemoteSubjectAverage> = fetchAllPages(
        account = account,
        path = HebeProtocol.SUBJECT_AVERAGE_PATH,
        serializer = RemoteSubjectAverage.serializer(),
        cursor = RemoteSubjectAverage::id,
        rowKey = RemoteSubjectAverage::id,
        query = gradesQuery(account, period),
    )

    /** VULCAN lists behaviour points here, for the whole school year rather than per term. */
    suspend fun notes(account: Account): List<RemoteNote> = fetchAllPages(
        account = account,
        path = HebeProtocol.NOTES_PATH,
        serializer = RemoteNote.serializer(),
        cursor = RemoteNote::id,
        rowKey = RemoteNote::id,
        query = { addQueryParameter("pupilId", account.pupil.id.toString()) },
    )

    suspend fun schoolInfo(account: Account): List<RemoteSchoolInfo> = fetchAllPages(
        account = account,
        path = HebeProtocol.SCHOOL_INFO_PATH,
        serializer = RemoteSchoolInfo.serializer(),
        cursor = RemoteSchoolInfo::id,
        rowKey = RemoteSchoolInfo::id,
        query = { addQueryParameter("pupilId", account.pupil.id.toString()) },
    )

    /** Every teacher of the school, not only this pupil's, so the rows are school-wide data. */
    suspend fun teachers(account: Account, period: Period): List<RemoteTeacher> = fetchAllPages(
        account = account,
        path = HebeProtocol.TEACHERS_PATH,
        serializer = RemoteTeacher.serializer(),
        cursor = RemoteTeacher::id,
        rowKey = RemoteTeacher::id,
        query = {
            addQueryParameter("pupilId", account.pupil.id.toString())
            addQueryParameter("periodId", period.id.toString())
        },
    )

    suspend fun exams(account: Account, from: LocalDate, to: LocalDate): List<RemoteExam> = fetchAllPages(
        account = account,
        path = HebeProtocol.EXAMS_PATH,
        serializer = RemoteExam.serializer(),
        cursor = RemoteExam::id,
        rowKey = RemoteExam::id,
        query = dateRangeQuery(account, from, to),
    )

    suspend fun vacations(account: Account, from: LocalDate, to: LocalDate): List<RemoteVacation> {
        val constituentId = constituentId(account)
        return fetchAllPages(
            account = account,
            path = HebeProtocol.VACATION_PATH,
            serializer = RemoteVacation.serializer(),
            cursor = RemoteVacation::id,
            rowKey = RemoteVacation::id,
            query = {
                dateRangeQuery(account, from, to)()
                addQueryParameter("constituentId", constituentId)
            },
        )
    }

    /** Null when the school has drawn no number for [day], which the server says with an empty envelope. */
    suspend fun luckyNumber(account: Account, day: LocalDate): RemoteLuckyNumber? {
        val constituentId = constituentId(account)
        val body = execute(
            pupilRequest(account, HebeProtocol.LUCKY_NUMBER_PATH, HebeProtocol.FIRST_ID) {
                addQueryParameter("pupilId", account.pupil.id.toString())
                addQueryParameter("constituentId", constituentId)
                addQueryParameter("day", day.toString())
            },
        )
        return decode(body, ApiEnvelope.serializer(RemoteLuckyNumber.serializer())).envelope
    }

    suspend fun presenceMonths(account: Account, period: Period): List<RemotePresenceMonth> {
        val body = execute(
            pupilRequest(account, HebeProtocol.PRESENCE_MONTHS_PATH, HebeProtocol.FIRST_ID) {
                addQueryParameter("pupilId", account.pupil.id.toString())
                addQueryParameter("periodId", period.id.toString())
            },
        )
        return decodeEnvelope(body, ListSerializer(RemotePresenceMonth.serializer()))
    }

    suspend fun bulletins(account: Account, kind: Bulletin, from: LocalDate, to: LocalDate) = fetchAllPages(
        account, "mobile/${kind.path}", RemoteBulletin.serializer(), RemoteBulletin::id,
        { it.id to (it.day?.toString() ?: it.date) },
    ) {
        when (kind) {
            Bulletin.Meetings, Bulletin.Announcements -> {
                addQueryParameter("pupilId", account.pupil.id.toString())
                if (kind == Bulletin.Meetings) addQueryParameter("from", from.toString())
                else addQueryParameter("view", "6")
            }
            else -> dateRangeQuery(account, from, to)()
        }
    }

    suspend fun addressBook(account: Account): List<MailAddress> {
        val url = "${apiRoot(account.unit)}/mobile/addressbook".toHttpUrl().newBuilder()
            .addQueryParameter("box", requireNotNull(account.mailbox).key).build()
        val request = Request.Builder().url(url).header("vHint", account.pupil.id.toString()).build()
        return decodeEnvelope(execute(request), ListSerializer(MailAddress.serializer()))
    }

    suspend fun messages(account: Account, folder: MailFolder) = fetchAllPages(
        account, "mobile/messages/${folder.path}/byBox", RemoteMail.serializer(), RemoteMail::id, RemoteMail::key,
    ) {
        addQueryParameter("box", requireNotNull(account.mailbox).key)
        addQueryParameter("pupilId", account.pupil.id.toString())
    }

    private fun MailAddress.asRecipient() = buildJsonObject {
        put("GlobalKey", key)
        put("Name", name)
    }

    suspend fun send(account: Account, recipients: List<MailAddress>, subject: String, content: String, thread: String?) {
        val sender = requireNotNull(account.mailbox)
        require(recipients.isNotEmpty() && subject.isNotBlank() && content.isNotBlank())
        submit(account, "messages", buildJsonObject {
            put("BoxKey", sender.key)
            put("Sender", sender.asRecipient())
            put("Receiver", buildJsonArray { recipients.forEach { add(it.asRecipient()) } })
            put("Subject", subject)
            put("Content", content)
            thread?.let { put("ThreadKey", it) }
        })
    }

    suspend fun markMessageRead(account: Account, key: String) = messageStatus(account, key, 1)

    suspend fun moveMessageToTrash(account: Account, key: String) = messageStatus(account, key, 2)

    private suspend fun messageStatus(account: Account, key: String, status: Int) =
        submit(account, "messages/status", buildJsonObject {
            put("BoxKey", requireNotNull(account.mailbox).key)
            put("MessageKey", key)
            put("Status", status)
        })

    suspend fun justify(account: Account, lessonClassId: Int, reason: String) {
        require(account.login?.loginRole?.trim().equals("opiekun", ignoreCase = true))
        require(reason.isNotBlank() && lessonClassId > 0)
        submit(account, "presence/justification/lesson", buildJsonObject {
            put("LessonClassId", lessonClassId)
            put("PupilId", account.pupil.id)
            account.pupil.loginId?.let { put("LoginId", it) }
            put("Reason", reason)
        })
    }

    /** A lost response must never silently resend a message or an absence request. */
    private suspend fun submit(account: Account, path: String, payload: JsonObject) {
        val body = json.encodeToString(ApiRequest.serializer(JsonObject.serializer()), apiRequest(payload))
        val request = Request.Builder().url("${apiRoot(account.unit)}/mobile/$path")
            .header("vHint", account.pupil.id.toString())
            .post(body.toRequestBody(HebeProtocol.JSON_CONTENT_TYPE.toMediaType())).build()
        execute(request, registerClient)
    }

    private fun constituentId(account: Account): String =
        requireNotNull(account.constituentUnit) { "Account has no constituent unit" }.id.toString()

    private fun gradesQuery(account: Account, period: Period): HttpUrl.Builder.() -> Unit = {
        addQueryParameter("unitId", account.unit.id.toString())
        addQueryParameter("pupilId", account.pupil.id.toString())
        addQueryParameter("periodId", period.id.toString())
    }

    private fun dateRangeQuery(account: Account, from: LocalDate, to: LocalDate): HttpUrl.Builder.() -> Unit = {
        addQueryParameter("pupilId", account.pupil.id.toString())
        addQueryParameter("dateFrom", from.toString())
        addQueryParameter("dateTo", to.toString())
    }

    /**
     * Follows `lastId` to the end of the data. Throwing beats returning early here: callers replace
     * their cached rows with this result, so a partial list would delete real ones.
     */
    private suspend fun <T> fetchAllPages(
        account: Account,
        path: String,
        serializer: KSerializer<T>,
        cursor: (T) -> Any,
        rowKey: (T) -> Any,
        query: HttpUrl.Builder.() -> Unit,
    ): List<T> {
        val rows = LinkedHashMap<Any, T>()
        var lastId: Any = HebeProtocol.FIRST_ID
        repeat(HebeProtocol.MAX_PAGES) {
            val body = execute(pupilRequest(account, path, lastId, query))
            val page = decodeEnvelope(body, ListSerializer(serializer))
            val sizeBefore = rows.size
            page.forEach { rows[rowKey(it)] = it }
            if (page.size < HebeProtocol.PAGE_SIZE || rows.size == sizeBefore) return rows.values.toList()
            lastId = cursor(page.last())
        }
        throw HebeMalformedResponseException("More than ${HebeProtocol.MAX_PAGES} pages from $path")
    }

    private fun pupilRequest(
        account: Account,
        path: String,
        lastId: Any,
        query: HttpUrl.Builder.() -> Unit,
    ): Request {
        val url = "${apiRoot(account.unit)}/$path".toHttpUrl().newBuilder()
            .apply(query)
            .addQueryParameter("lastSyncDate", HebeProtocol.FIRST_SYNC_DATE)
            .addQueryParameter("lastId", lastId.toString())
            .addQueryParameter("pageSize", HebeProtocol.PAGE_SIZE.toString())
            .build()
        return Request.Builder().url(url).header("vHint", account.pupil.id.toString()).build()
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
    private suspend fun execute(request: Request, client: OkHttpClient = signedClient): String {
        val (httpCode, body) = client.newCall(request).executeAsync().use { response ->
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
            ?: throw HebeMalformedResponseException("Successful response has no envelope")

    private fun <T> decode(body: String, serializer: KSerializer<T>): T = try {
        json.decodeFromString(serializer, body)
    } catch (e: SerializationException) {
        throw HebeMalformedResponseException(e.message.orEmpty().substringBefore("JSON input").trim())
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
        val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }
        val TIMESTAMP_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT)
    }
}
