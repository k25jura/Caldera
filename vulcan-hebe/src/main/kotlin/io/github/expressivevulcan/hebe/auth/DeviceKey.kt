package io.github.expressivevulcan.hebe.auth

import java.security.MessageDigest
import java.util.Base64

/**
 * The RSA-2048 identity VULCAN knows this device by. Only the public half ever leaves the
 * implementation, so a hardware-backed key fits without the protocol code seeing key material.
 */
interface DeviceKey {

    /** X.509 SubjectPublicKeyInfo DER encoding of the public key. */
    val publicKeyDer: ByteArray

    /** Returns a SHA256withRSA (PKCS#1 v1.5) signature. May block; never call on the main thread. */
    fun sign(data: ByteArray): ByteArray

    /** The `Certificate` sent at registration: the base64 public key, for type RSA_PEM. */
    val certificate: String
        get() = Base64.getEncoder().encodeToString(publicKeyDer)

    /** The id the server files this key under, sent back as `keyId` on every signed request. */
    val fingerprint: String
        get() = MessageDigest.getInstance("MD5").digest(certificate.toByteArray()).toHexString()
}
