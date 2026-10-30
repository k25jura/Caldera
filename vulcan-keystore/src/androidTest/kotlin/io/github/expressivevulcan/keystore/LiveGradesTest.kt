package io.github.expressivevulcan.keystore

import android.os.Build
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.expressivevulcan.hebe.HebeClient
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The Milestone 1 checkpoint: real pairing, real signed requests, raw grades in logcat. It spends
 * the token in live-test.properties and skips itself when that file has no values, so ordinary test
 * runs stay offline. Every run leaves a device entry under Dostęp mobilny in the web register.
 */
@RunWith(AndroidJUnit4::class)
class LiveGradesTest {

    @Test
    fun registersFetchesAccountsAndPrintsRawGrades() = runBlocking {
        val arguments = InstrumentationRegistry.getArguments()
        val token = arguments.getString("vulcanToken").orEmpty()
        val symbol = arguments.getString("vulcanSymbol").orEmpty()
        val pin = arguments.getString("vulcanPin").orEmpty()
        assumeTrue("live-test.properties is not filled in", listOf(token, symbol, pin).none(String::isBlank))

        val alias = "live-test-device-key"
        AndroidKeyStoreDeviceKey.delete(alias)
        val client = HebeClient(AndroidKeyStoreDeviceKey.getOrCreate(alias), deviceModel = Build.MODEL)

        val registration = client.register(token = token, pin = pin, symbol = symbol)
        val accounts = client.accounts(registration.tenantUrl)
        Log.i(TAG, "Registered at ${registration.tenantUrl} with ${accounts.size} account(s)")
        assertTrue("The server returned no accounts", accounts.isNotEmpty())

        accounts.forEach { account ->
            client.gradesRawJson(account).chunked(LOGCAT_LINE).forEach { Log.i(TAG, it) }
        }
    }

    private companion object {
        const val TAG = "VulcanLive"
        const val LOGCAT_LINE = 3000 // logcat cuts a single entry off at about 4 KB
    }
}
