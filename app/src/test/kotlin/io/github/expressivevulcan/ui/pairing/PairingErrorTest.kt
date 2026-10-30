package io.github.expressivevulcan.ui.pairing

import io.github.expressivevulcan.data.NoAccountsException
import io.github.expressivevulcan.hebe.HebeApiException
import io.github.expressivevulcan.hebe.HebeHttpException
import io.github.expressivevulcan.hebe.UnknownSymbolException
import io.github.expressivevulcan.hebe.UnknownTokenPrefixException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.SocketTimeoutException

class PairingErrorTest {

    private fun api(code: Int) = HebeApiException(code, "server text").toPairingError()

    @Test
    fun `each credential problem gets the message that tells the pupil what to fix`() {
        assertEquals(PairingError.WrongPin, api(203))
        assertEquals(PairingError.WrongToken, api(202))
        assertEquals(PairingError.UsedToken, api(201))
        assertEquals(PairingError.ExpiredToken, api(204))
        assertEquals(PairingError.AppUnsupported, api(110))
    }

    @Test
    fun `routing and account problems map to their own messages`() {
        assertEquals(PairingError.UnknownSymbol, UnknownSymbolException("x").toPairingError())
        assertEquals(PairingError.UnknownTokenPrefix, UnknownTokenPrefixException("ZZ9").toPairingError())
        assertEquals(PairingError.NoAccounts, NoAccountsException().toPairingError())
    }

    @Test
    fun `a dropped connection reads as a network problem, not a bad token`() {
        assertEquals(PairingError.Network, SocketTimeoutException().toPairingError())
    }

    @Test
    fun `anything else keeps the server's own words so it can be diagnosed`() {
        val api = api(999) as PairingError.Other
        assertTrue(api.detail, "server text" in api.detail)
        val http = HebeHttpException(503).toPairingError() as PairingError.Other
        assertTrue(http.detail, "503" in http.detail)
    }
}
