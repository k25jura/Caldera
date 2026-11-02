package io.github.expressivevulcan.hebe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

class HebeQrCodeTest {

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(HebeProtocol.QR_KEY.toByteArray(), "AES"))
        return Base64.getEncoder().encodeToString(cipher.doFinal(plain.toByteArray()))
    }

    @Test
    fun decodesTokenAndSymbol() {
        assertEquals(
            QrPairing("3S1ABCDEF", "powiat_1"),
            HebeQrCode.decode(encrypt("CERT#https://h.example/powiat_1/mobile-api#3S1ABCDEF#ENDCERT")),
        )
    }

    @Test
    fun toleratesLineBreaksInTheEncodedValue() {
        val wrapped = encrypt("CERT#https://h.example/powiat_1/mobile-api#3S1ABCDEF#ENDCERT").chunked(16).joinToString("\r\n")
        assertEquals(QrPairing("3S1ABCDEF", "powiat_1"), HebeQrCode.decode(wrapped))
    }

    @Test
    fun rejectsAnythingElse() {
        assertNull(HebeQrCode.decode("https://example.com"))
        assertNull(HebeQrCode.decode(encrypt("CERT#nonsense")))
        assertNull(HebeQrCode.decode(""))
    }
}
