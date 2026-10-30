package io.github.expressivevulcan.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.expressivevulcan.data.VulcanRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn

enum class AppDestination { Loading, Pairing, Home }

/** Follows the stored account, so pairing and signing out change screens with no navigation calls. */
class AppViewModel(repository: VulcanRepository) : ViewModel() {

    var pairingVisits = 0
        private set

    var homeVisits = 0
        private set

    val destination: StateFlow<AppDestination> = repository.account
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
