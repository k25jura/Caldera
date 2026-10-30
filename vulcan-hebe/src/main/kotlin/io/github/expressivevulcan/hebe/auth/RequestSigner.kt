package io.github.expressivevulcan.hebe.auth

import java.net.URLEncoder
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Locale

internal data class SignatureHeaders(
    val canonicalUrl: String,
    val date: String,
    val digest: String?,
    val signature: String,
)

// Pinned to English and 24-hour time: the device locale is Polish, and upstream's Android signer
// shipped `hh` here, which signs 16:03 as 04:03.
private val DATE_FORMAT = DateTimeFormatter
    .ofPattern("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.ENGLISH)
    .withZone(ZoneOffset.UTC)

private val API_PATH = Regex("api/mobile/.+")

internal fun DeviceKey.signRequest(path: String, body: ByteArray?, timestamp: Instant): SignatureHeaders {
    val canonicalUrl = canonicalUrl(path)
    val digest = body?.let(::sha256Base64)
    val date = DATE_FORMAT.format(timestamp)

    // Order is part of the signature: the values are concatenated exactly as the names are listed.
    val signed = buildList {
        add("vCanonicalUrl" to canonicalUrl)
        if (digest != null) add("Digest" to digest)
        add("vDate" to date)
    }
    val names = signed.joinToString(" ") { it.first }
    val values = signed.joinToString("") { it.second }
    val signature = Base64.getEncoder().encodeToString(sign(values.toByteArray()))

    return SignatureHeaders(
        canonicalUrl = canonicalUrl,
        date = date,
        digest = digest?.let { "SHA-256=$it" },
        signature = """keyId="$fingerprint",headers="$names",algorithm="sha256withrsa",signature=Base64(SHA256withRSA($signature))""",
    )
}

private fun canonicalUrl(path: String): String {
    val apiPath = requireNotNull(API_PATH.find(path)) { "Not a mobile API path: $path" }.value
    return URLEncoder.encode(apiPath, Charsets.UTF_8).replace("+", "%20").lowercase(Locale.ROOT)
}

private fun sha256Base64(bytes: ByteArray): String =
    Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(bytes))
