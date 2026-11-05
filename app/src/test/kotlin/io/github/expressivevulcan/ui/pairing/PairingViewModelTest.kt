package io.github.expressivevulcan.ui.pairing

import io.github.expressivevulcan.data.AccountManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

class PairingViewModelTest {

    // The QR events never reach the manager, which needs a Context and a database to build.
    private fun viewModel(adding: Boolean = false): PairingViewModel {
        val unsafe = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe")
            .apply { isAccessible = true }.get(null) as sun.misc.Unsafe
        val accounts = unsafe.allocateInstance(AccountManager::class.java) as AccountManager
        return PairingViewModel(accounts, adding = adding, releaseScope = CoroutineScope(Job()))
    }

    // HebeProtocol is internal to :vulcan-hebe, so the key from szkolny-android's VulcanQrEncryptionUtils is repeated.
    private val qrKey = "tDVS4ykCBBAeN33h"

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(qrKey.toByteArray(), "AES"))
        return Base64.getEncoder().encodeToString(cipher.doFinal(plain.toByteArray()))
    }

    private val goodCode get() = encrypt("CERT#https://h.example/powiat_1/mobile-api#3S1ABCDEF#ENDCERT")

    // A launch would need the main dispatcher, which a unit test has none of, so reaching it fails the test.
    @Test
    fun sampleDataIsNotOfferedWhileAddingAnAccount() {
        val model = viewModel(adding = true)

        model.onEvent(PairingEvent.UseSampleData)

        assertEquals(PairingUiState(), model.state.value)
    }

    @Test
    fun startsOnText() {
        val state = viewModel().state.value

        assertEquals(PairingMode.Text, state.mode)
        assertFalse(state.qrFilled)
        assertFalse(state.qrError)
    }

    @Test
    fun goodCodeFillsTokenAndSymbol() {
        val model = viewModel()
        model.onEvent(PairingEvent.SelectMode(PairingMode.Qr))

        model.onEvent(PairingEvent.QrRead(goodCode))

        val state = model.state.value
        assertEquals(PairingMode.Qr, state.mode)
        assertEquals("3S1ABCDEF", state.token)
        assertEquals("powiat_1", state.symbol)
        assertTrue(state.qrFilled)
        assertFalse(state.qrError)
    }

    @Test
    fun badCodeSetsErrorAndKeepsScanning() {
        val model = viewModel()
        model.onEvent(PairingEvent.SelectMode(PairingMode.Qr))

        model.onEvent(PairingEvent.QrRead("https://example.com"))

        val state = model.state.value
        assertTrue(state.qrError)
        assertFalse(state.qrFilled)
        assertEquals("", state.token)
    }

    @Test
    fun aGoodCodeAfterABadOneClearsTheError() {
        val model = viewModel()
        model.onEvent(PairingEvent.SelectMode(PairingMode.Qr))
        model.onEvent(PairingEvent.QrRead("nonsense"))

        model.onEvent(PairingEvent.QrRead(goodCode))

        assertFalse(model.state.value.qrError)
        assertTrue(model.state.value.qrFilled)
    }

    @Test
    fun leavingQrAfterAReadClearsTokenAndSymbol() {
        val model = viewModel()
        model.onEvent(PairingEvent.SelectMode(PairingMode.Qr))
        model.onEvent(PairingEvent.QrRead(goodCode))

        model.onEvent(PairingEvent.SelectMode(PairingMode.Text))

        val state = model.state.value
        assertEquals("", state.token)
        assertEquals("", state.symbol)
        assertFalse(state.qrFilled)
    }

    @Test
    fun framesAfterTheScannerLeftChangeNothing() {
        val model = viewModel()
        model.onEvent(PairingEvent.SelectMode(PairingMode.Qr))
        model.onEvent(PairingEvent.QrRead(goodCode))
        val filled = model.state.value

        model.onEvent(PairingEvent.QrRead("nonsense"))
        model.onEvent(PairingEvent.QrRead(encrypt("CERT#https://h.example/other/mobile-api#OTHERTOK#ENDCERT")))
        assertEquals(filled, model.state.value)

        // And on the Text form nothing reads at all.
        val text = viewModel()
        text.onEvent(PairingEvent.QrRead(goodCode))
        assertEquals(PairingUiState(), text.state.value)
    }

    @Test
    fun typingClearsError() {
        val model = viewModel()
        model.onEvent(PairingEvent.SelectMode(PairingMode.Qr))
        model.onEvent(PairingEvent.QrRead("nonsense"))

        model.onEvent(PairingEvent.PinChanged("1"))

        assertFalse(model.state.value.qrError)
    }
}
