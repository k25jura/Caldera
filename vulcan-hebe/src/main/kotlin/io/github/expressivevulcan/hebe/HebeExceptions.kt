package io.github.expressivevulcan.hebe

sealed class HebeException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** No routing rule matches the token. Carries only the prefix: the rest of a token is a credential. */
class UnknownTokenPrefixException(val prefix: String) : HebeException("No VULCAN server for token prefix '$prefix'")

/** The server has no tenant under this symbol, which almost always means a typo at pairing. */
class UnknownSymbolException(val symbol: String) : HebeException("VULCAN has no tenant for symbol '$symbol'")

class HebeHttpException(val code: Int) : HebeException("VULCAN answered HTTP $code")

/**
 * The server answered, but not with the JSON this client understands. Often a maintenance page.
 * [detail] names what was wrong. The parser's own exception is not kept as a cause, because its
 * message quotes the response, and that is the pupil's grades.
 */
class HebeMalformedResponseException(val detail: String) : HebeException("Response is not the expected JSON: $detail")

/** The server rejected the request through the `Status` block of an HTTP 200 response. */
class HebeApiException(val code: Int, val serverMessage: String) : HebeException("VULCAN status $code: $serverMessage") {

    val reason: Reason = Reason.entries.firstOrNull { code in it.codes } ?: Reason.Unknown

    // Codes from bbrjpl1310b/iris _http_client.py, plus 108 and 110 as answered by the live server on
    // 2026-10-30. Anything newer stays Unknown with its raw code.
    enum class Reason(vararg val codes: Int) {
        InternalServerError(-1),
        InvalidSignature(100),
        InvalidBody(101),
        MissingHeader(102),
        InvalidHeader(103),
        MissingUnitSymbol(104),
        CertificateNotFound(108, 154),

        /** The tenant refuses this app identity outright, whatever the token and PIN are. */
        AppUnsupported(110),
        EntityNotFound(200),
        UsedToken(201),
        WrongToken(202),
        WrongPin(203),
        ExpiredToken(204),
        InvalidParameter(206),
        ConstraintViolation(214),
        Unknown,
    }
}
