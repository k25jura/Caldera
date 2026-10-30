package io.github.expressivevulcan.ui.pairing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.expressivevulcan.data.NoAccountsException
import io.github.expressivevulcan.data.VulcanRepository
import io.github.expressivevulcan.hebe.HebeException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

data class PairingUiState(
    val token: String = "",
    val symbol: String = "",
    val pin: String = "",
    val isBusy: Boolean = false,
    val error: PairingError? = null,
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
}

class PairingViewModel(private val repository: VulcanRepository) : ViewModel() {

    private val mutableState = MutableStateFlow(PairingUiState())
    val state: StateFlow<PairingUiState> = mutableState.asStateFlow()

    fun onEvent(event: PairingEvent) {
        when (event) {
            is PairingEvent.TokenChanged -> mutableState.update { it.copy(token = event.value, error = null) }
            is PairingEvent.SymbolChanged -> mutableState.update { it.copy(symbol = event.value, error = null) }
            is PairingEvent.PinChanged -> mutableState.update { it.copy(pin = event.value, error = null) }
            PairingEvent.Connect -> connect()
            PairingEvent.UseSampleData -> viewModelScope.launch { repository.loadSampleData() }
        }
    }

    private fun connect() {
        val current = mutableState.value
        if (!current.canConnect) return
        mutableState.update { it.copy(isBusy = true, error = null) }

        viewModelScope.launch {
            val error = try {
                repository.pair(current.token, current.pin, current.symbol)
                null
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
}
