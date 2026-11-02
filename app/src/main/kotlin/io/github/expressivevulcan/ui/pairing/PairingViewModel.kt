package io.github.expressivevulcan.ui.pairing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.expressivevulcan.data.AccountManager
import io.github.expressivevulcan.data.NoAccountsException
import io.github.expressivevulcan.data.PairingResult
import io.github.expressivevulcan.data.PairingSession
import io.github.expressivevulcan.data.PupilChoice
import io.github.expressivevulcan.hebe.HebeException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

data class PairingUiState(
    val token: String = "",
    val symbol: String = "",
    val pin: String = "",
    val isBusy: Boolean = false,
    val error: PairingError? = null,
    val choices: List<PupilChoice> = emptyList(),
) {
    val canConnect: Boolean
        get() = !isBusy && token.isNotBlank() && symbol.isNotBlank() && pin.isNotBlank()
}

sealed interface PairingEvent {
    data class TokenChanged(val value: String) : PairingEvent
    data class SymbolChanged(val value: String) : PairingEvent
    data class PinChanged(val value: String) : PairingEvent
    data object Connect : PairingEvent
    data object UseSampleData : PairingEvent

    /** Sent when the add page opens. Pupils on the active login need no token, so they come first. */
    data object OfferOtherPupils : PairingEvent
    data class PickPupil(val id: Int) : PairingEvent

    /** Every way out of the chooser or the page ends here, and it clears the form with the spent token. */
    data object Cancel : PairingEvent
}

/** One call at a time: the form is busy during each, so two sessions never overlap. */
class PairingViewModel(
    private val accounts: AccountManager,
    private val adding: Boolean,
    private val releaseScope: CoroutineScope,
) : ViewModel() {

    private val mutableState = MutableStateFlow(PairingUiState())
    val state: StateFlow<PairingUiState> = mutableState.asStateFlow()

    private var running: Job? = null
    private var offered = false

    // Null while the chooser lists pupils of the active login, which have no session to end.
    private var session: PairingSession? = null

    fun onEvent(event: PairingEvent) {
        when (event) {
            is PairingEvent.TokenChanged -> mutableState.update { it.copy(token = event.value, error = null) }
            is PairingEvent.SymbolChanged -> mutableState.update { it.copy(symbol = event.value, error = null) }
            is PairingEvent.PinChanged -> mutableState.update { it.copy(pin = event.value, error = null) }
            PairingEvent.Connect -> connect()
            PairingEvent.UseSampleData -> viewModelScope.launch { accounts.activeRepository.value.loadSampleData() }
            PairingEvent.OfferOtherPupils -> offerOtherPupils()
            is PairingEvent.PickPupil -> pick(event.id)
            PairingEvent.Cancel -> cancel()
        }
    }

    private fun connect() {
        val current = mutableState.value
        if (!current.canConnect) return
        mutableState.update { it.copy(isBusy = true, error = null) }

        running = viewModelScope.launch {
            val error = try {
                when (val result = accounts.pair(current.token, current.pin, current.symbol)) {
                    is PairingResult.Added -> null
                    is PairingResult.ChoosePupil -> {
                        session = result.session
                        mutableState.update { it.copy(choices = result.choices) }
                        null
                    }
                    PairingResult.AlreadyAdded -> PairingError.AlreadyAdded
                }
            } catch (e: HebeException) {
                e.toPairingError()
            } catch (e: IOException) {
                e.toPairingError()
            } catch (e: NoAccountsException) {
                e.toPairingError()
            }
            mutableState.update { it.copy(isBusy = false, error = error) }
        }
    }

    private fun offerOtherPupils() {
        if (!adding || offered) return
        offered = true
        mutableState.update { it.copy(isBusy = true) }

        running = viewModelScope.launch {
            val others = accounts.otherPupils()
            mutableState.update { it.copy(isBusy = false, choices = others) }
        }
    }

    private fun pick(pupilId: Int) {
        if (mutableState.value.isBusy) return
        val chosen = session
        mutableState.update { it.copy(isBusy = true, error = null) }

        running = viewModelScope.launch {
            val error = try {
                val known = accounts.accounts.first().map { it.id }
                val id = if (chosen != null) accounts.addPupil(chosen, pupilId) else accounts.addFromExistingLogin(pupilId)
                // A pupil who reached the phone meanwhile comes back as their old row, and nothing activates.
                if (id in known) PairingError.AlreadyAdded else null
            } catch (e: CancellationException) {
                // An IllegalStateException too, and Cancel has already cleaned up after it.
                throw e
            } catch (e: HebeException) {
                e.toPairingError()
            } catch (e: IOException) {
                e.toPairingError()
            } catch (_: IllegalStateException) {
                PairingError.NotAdded
            } catch (_: IllegalArgumentException) {
                PairingError.NotAdded
            }
            if (error != null) release()
            mutableState.update { it.copy(isBusy = false, error = error, choices = if (error == null) it.choices else emptyList()) }
        }
    }

    private fun cancel() {
        running?.cancel()
        release()
        offered = false
        mutableState.value = PairingUiState()
    }

    // In its own scope, as the page may be going away with this ViewModel.
    private fun release() {
        session?.let { releaseScope.launch { accounts.cancelPairing(it) } }
        session = null
    }
}
