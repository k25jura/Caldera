package io.github.expressivevulcan.keystore

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import io.github.expressivevulcan.hebe.auth.DeviceKey
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature

/**
 * A [DeviceKey] whose private half lives in the Android KeyStore and can only ever be used, never
 * read. Uninstalling the app destroys it, so the device has to be paired again afterwards.
 */
class AndroidKeyStoreDeviceKey private constructor(
    private val privateKey: PrivateKey,
    override val publicKeyDer: ByteArray,
) : DeviceKey {

    override fun sign(data: ByteArray): ByteArray = Signature.getInstance(SIGNATURE_ALGORITHM).run {
        initSign(privateKey)
        update(data)
        sign()
    }

    companion object {
        const val DEFAULT_ALIAS = "vulcan-device-key"

        private const val PROVIDER = "AndroidKeyStore"
        private const val KEY_SIZE_BITS = 2048
        private const val SIGNATURE_ALGORITHM = "SHA256withRSA"

        /** Loads the key under [alias], generating it first if needed. Generation can take seconds. */
        fun getOrCreate(alias: String = DEFAULT_ALIAS): AndroidKeyStoreDeviceKey {
            val keyStore = keyStore()
            if (!keyStore.containsAlias(alias)) generate(alias)

            val entry = keyStore.getEntry(alias, null) as KeyStore.PrivateKeyEntry
            return AndroidKeyStoreDeviceKey(entry.privateKey, entry.certificate.publicKey.encoded)
        }

        fun delete(alias: String = DEFAULT_ALIAS) = keyStore().deleteEntry(alias)

        private fun generate(alias: String) {
            val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
                .setKeySize(KEY_SIZE_BITS)
                .setDigests(KeyProperties.DIGEST_SHA256)
                .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
                .build()
            KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, PROVIDER).run {
                initialize(spec)
                generateKeyPair()
            }
        }

        private fun keyStore(): KeyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }
    }
}
