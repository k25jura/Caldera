package io.github.expressivevulcan.keystore

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.security.KeyFactory
import java.security.KeyStore
import java.security.PublicKey
import java.security.Signature
import java.security.interfaces.RSAPublicKey
import java.security.spec.X509EncodedKeySpec

@RunWith(AndroidJUnit4::class)
class AndroidKeyStoreDeviceKeyTest {

    private val alias = "test-device-key"

    @After
    fun deleteKey() = AndroidKeyStoreDeviceKey.delete(alias)

    private fun publicKeyOf(key: AndroidKeyStoreDeviceKey): PublicKey =
        KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(key.publicKeyDer))

    @Test
    fun generatesAnRsa2048Key() {
        val key = AndroidKeyStoreDeviceKey.getOrCreate(alias)

        assertEquals(2048, (publicKeyOf(key) as RSAPublicKey).modulus.bitLength())
    }

    @Test
    fun signatureVerifiesAsSha256WithRsaAgainstTheExportedPublicKey() {
        val key = AndroidKeyStoreDeviceKey.getOrCreate(alias)
        val message = "vCanonicalUrlFri, 30 Oct 2026 07:45:01 GMT".toByteArray()

        val signature = key.sign(message)

        val valid = Signature.getInstance("SHA256withRSA").run {
            initVerify(publicKeyOf(key))
            update(message)
            verify(signature)
        }
        assertTrue(valid)
    }

    @Test
    fun aSecondCallReusesTheRegisteredKey() {
        val first = AndroidKeyStoreDeviceKey.getOrCreate(alias)
        val second = AndroidKeyStoreDeviceKey.getOrCreate(alias)

        assertArrayEquals(first.publicKeyDer, second.publicKeyDer)
    }

    @Test
    fun deleteDropsTheKeyForGood() {
        val first = AndroidKeyStoreDeviceKey.getOrCreate(alias)

        AndroidKeyStoreDeviceKey.delete(alias)

        assertFalse(first.publicKeyDer.contentEquals(AndroidKeyStoreDeviceKey.getOrCreate(alias).publicKeyDer))
    }

    @Test
    fun privateKeyMaterialCannotBeExported() {
        AndroidKeyStoreDeviceKey.getOrCreate(alias)

        val entry = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            .getEntry(alias, null) as KeyStore.PrivateKeyEntry

        assertNull(entry.privateKey.encoded)
    }
}
