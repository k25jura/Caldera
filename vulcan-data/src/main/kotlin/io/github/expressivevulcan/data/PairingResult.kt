package io.github.expressivevulcan.data

import io.github.expressivevulcan.hebe.Account

sealed interface PairingResult {
    data class Added(val accountId: String) : PairingResult

    /** Several pupils on the login. [AccountManager.addPupil] or [AccountManager.cancelPairing] must follow. */
    data class ChoosePupil(val choices: List<PupilChoice>, val session: PairingSession) : PairingResult

    /** Every pupil on the login is on the phone already, and the new key has been deleted. */
    data object AlreadyAdded : PairingResult
}

data class PupilChoice(val pupilId: Int, val name: String, val classDisplay: String?)

/** A login registered and fetched, with nothing yet written. Only [AccountManager] reads it. */
class PairingSession internal constructor(
    internal val keyAlias: String,
    internal val tenantUrl: String,
    internal val accounts: List<Account>,
    internal val remote: VulcanRemote,
) {
    // Written under AccountManager's lock. Once set the key may be gone, so nothing can be added.
    internal var ended = false

    // Written under the same lock. Once a row has held the key, no row left means it was deleted.
    internal var keyInRegistry = false
}

internal fun Account.toChoice() = PupilChoice(pupil.id, fullName(), classDisplay)
