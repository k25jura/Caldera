package io.github.expressivevulcan.data

import io.github.expressivevulcan.hebe.Account
import io.github.expressivevulcan.hebe.HebeClient
import io.github.expressivevulcan.hebe.Period
import io.github.expressivevulcan.hebe.Registration
import io.github.expressivevulcan.hebe.RemoteAttendance
import io.github.expressivevulcan.hebe.RemoteGrade
import io.github.expressivevulcan.hebe.RemoteLesson
import io.github.expressivevulcan.keystore.AndroidKeyStoreDeviceKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.time.Duration
import java.time.LocalDate

/** The network as the repository sees it. */
interface VulcanRemote {
    suspend fun register(token: String, pin: String, symbol: String): Registration
    suspend fun accounts(tenantUrl: String): List<Account>
    suspend fun grades(account: Account, period: Period): List<RemoteGrade>
    suspend fun timetable(account: Account, from: LocalDate, to: LocalDate): List<RemoteLesson>
    suspend fun attendance(account: Account, from: LocalDate, to: LocalDate): List<RemoteAttendance>
    suspend fun forgetDevice()
}

/** The real server, signing with this device's KeyStore key. */
class HebeRemote(
    private val deviceModel: String,
    private val httpClient: OkHttpClient = morningSurgeClient(),
) : VulcanRemote {

    private val clientLock = Mutex()
    private var client: HebeClient? = null

    // Key generation can take seconds, so the client is built on first use and off the main thread.
    private suspend fun client(): HebeClient = clientLock.withLock {
        client ?: withContext(Dispatchers.IO) {
            HebeClient(AndroidKeyStoreDeviceKey.getOrCreate(), deviceModel, httpClient)
        }.also { client = it }
    }

    override suspend fun register(token: String, pin: String, symbol: String) = client().register(token, pin, symbol)

    override suspend fun accounts(tenantUrl: String) = client().accounts(tenantUrl)

    override suspend fun grades(account: Account, period: Period) = client().grades(account, period)

    override suspend fun timetable(account: Account, from: LocalDate, to: LocalDate) =
        client().timetable(account, from, to)

    override suspend fun attendance(account: Account, from: LocalDate, to: LocalDate) =
        client().attendance(account, from, to)

    override suspend fun forgetDevice() = clientLock.withLock {
        withContext(Dispatchers.IO) { AndroidKeyStoreDeviceKey.delete() }
        client = null
    }

    private companion object {
        // VULCAN slows right down when a whole country checks grades before first lesson.
        fun morningSurgeClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(Duration.ofSeconds(15))
            .readTimeout(Duration.ofSeconds(30))
            .build()
    }
}
