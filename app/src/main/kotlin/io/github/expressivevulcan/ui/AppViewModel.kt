package io.github.expressivevulcan.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.expressivevulcan.data.AccountManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn

enum class AppDestination { Loading, Pairing, Home }

/**
 * Follows the active account, so pairing and signing out change screens with no navigation calls.
 * The last account's sign-out closes its repository just before the next arrives, and a read on it
 * ends with a cancellation. That ends only the inner flow here, so the next repository picks it up.
 */
class AppViewModel(accounts: AccountManager, ready: Flow<Boolean>) : ViewModel() {

    var pairingVisits = 0
        private set

    var homeVisits = 0
        private set

    val activeAccountId: StateFlow<String?> = accounts.activeAccountId

    // Holds at Loading, and so at the splash, until the manager has something to read.
    @OptIn(ExperimentalCoroutinesApi::class)
    val destination: StateFlow<AppDestination> = flow {
        ready.first { it }
        emitAll(accounts.activeRepository)
    }
        .flatMapLatest { it.account }
        .map { if (it == null) AppDestination.Pairing else AppDestination.Home }
        .distinctUntilChanged()
        .onEach {
            when (it) {
                AppDestination.Pairing -> pairingVisits++
                AppDestination.Home -> homeVisits++
                AppDestination.Loading -> Unit
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppDestination.Loading)
}
