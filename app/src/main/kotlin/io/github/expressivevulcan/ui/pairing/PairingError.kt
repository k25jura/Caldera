package io.github.expressivevulcan.ui.pairing

import io.github.expressivevulcan.data.NoAccountsException
import io.github.expressivevulcan.hebe.HebeApiException
import io.github.expressivevulcan.hebe.UnknownSymbolException
import io.github.expressivevulcan.hebe.UnknownTokenPrefixException
import java.io.IOException

sealed interface PairingError {
    data object WrongPin : PairingError
    data object WrongToken : PairingError
    data object UsedToken : PairingError
    data object ExpiredToken : PairingError
    data object UnknownSymbol : PairingError
    data object UnknownTokenPrefix : PairingError
    data object AppUnsupported : PairingError
    data object NoAccounts : PairingError
    data object AlreadyAdded : PairingError

    /** The session ended or the pupil left the login. The app's own wording, so never [Other]. */
    data object NotAdded : PairingError
    data object Network : PairingError
    data class Other(val detail: String) : PairingError
}

fun Exception.toPairingError(): PairingError = when (this) {
    is HebeApiException -> when (reason) {
        HebeApiException.Reason.WrongPin -> PairingError.WrongPin
        HebeApiException.Reason.WrongToken -> PairingError.WrongToken
        HebeApiException.Reason.UsedToken -> PairingError.UsedToken
        HebeApiException.Reason.ExpiredToken -> PairingError.ExpiredToken
        HebeApiException.Reason.AppUnsupported -> PairingError.AppUnsupported
        else -> PairingError.Other(message.orEmpty())
    }
    is UnknownSymbolException -> PairingError.UnknownSymbol
    is UnknownTokenPrefixException -> PairingError.UnknownTokenPrefix
    is NoAccountsException -> PairingError.NoAccounts
    is IOException -> PairingError.Network
    else -> PairingError.Other(message.orEmpty())
}
