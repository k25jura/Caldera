package io.github.expressivevulcan.hebe

import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/** What VULCAN's "add a device" QR code carries: the single-use token and the tenant symbol. */
data class QrPairing(val token: String, val symbol: String)

object HebeQrCode {

    private val payload = Regex("CERT#https?://[^/]+/([A-Za-z0-9_-]+)/[^#]+#([A-Za-z0-9]+)#ENDCERT")

    /** Returns null for anything that is not a VULCAN pairing code. The token is never logged. */
    fun decode(value: String): QrPairing? = try {
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(HebeProtocol.QR_KEY.toByteArray(), "AES"))
        val plain = String(cipher.doFinal(Base64.getMimeDecoder().decode(value.trim())), Charsets.UTF_8)
        payload.matchEntire(plain)?.let { QrPairing(token = it.groupValues[2], symbol = it.groupValues[1]) }
    } catch (_: Exception) {
        null
    }
}
