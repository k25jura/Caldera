package io.github.expressivevulcan.hebe

import io.github.expressivevulcan.hebe.auth.DeviceKey
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.PublicKey
import java.security.Signature
import java.security.interfaces.RSAPrivateCrtKey
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.RSAPublicKeySpec
import java.util.Base64

/** In-memory stand-in for the AndroidKeyStore key, so protocol tests run on a plain JVM. */
internal class SoftwareDeviceKey(val publicKey: PublicKey, private val privateKey: PrivateKey) : DeviceKey {

    override val publicKeyDer: ByteArray = publicKey.encoded

    override fun sign(data: ByteArray): ByteArray = Signature.getInstance("SHA256withRSA").run {
        initSign(privateKey)
        update(data)
        sign()
    }
}

internal fun newSoftwareKey(): SoftwareDeviceKey {
    val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    return SoftwareDeviceKey(pair.public, pair.private)
}

/** The private key from wulkanowy/uonet-request-signer's SignerTest (MIT), kept for its known answers. */
internal fun upstreamVectorKey(): SoftwareDeviceKey {
    val encoded = SoftwareDeviceKey::class.java.getResource("/upstream-signer-key.pkcs8.b64")!!.readText().trim()
    val factory = KeyFactory.getInstance("RSA")
    val private = factory.generatePrivate(PKCS8EncodedKeySpec(Base64.getDecoder().decode(encoded))) as RSAPrivateCrtKey
    val public = factory.generatePublic(RSAPublicKeySpec(private.modulus, private.publicExponent))
    return SoftwareDeviceKey(public, private)
}
