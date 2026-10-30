package io.github.expressivevulcan.hebe.auth

import io.github.expressivevulcan.hebe.HebeProtocol
import okhttp3.Interceptor
import okhttp3.Response
import okio.Buffer
import java.time.Clock

/**
 * Hashes the body and signs every call with [key]. Runs on OkHttp's dispatcher threads, which is
 * what keeps a slow KeyStore signature off the main thread.
 */
internal class SigningInterceptor(
    private val key: DeviceKey,
    private val deviceModel: String,
    private val clock: Clock,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val body = original.body?.let { requestBody -> Buffer().also(requestBody::writeTo).readByteArray() }

        // Path only, as wulkanowy/sdk and iris sign it; both run against query strings like this one.
        val signature = key.signRequest(original.url.encodedPath, body, clock.instant())

        val signed = original.newBuilder()
            .header("User-Agent", HebeProtocol.USER_AGENT)
            .header("vOS", HebeProtocol.DEVICE_OS)
            .header("vDeviceModel", deviceModel)
            .header("vAPI", HebeProtocol.API_VERSION.toString())
            .header("vVersionCode", HebeProtocol.APP_VERSION_CODE)
            .header("vCanonicalUrl", signature.canonicalUrl)
            .header("vDate", signature.date)
            .header("Signature", signature.signature)
            .apply { signature.digest?.let { header("Digest", it) } }
            .build()

        return chain.proceed(signed)
    }
}
