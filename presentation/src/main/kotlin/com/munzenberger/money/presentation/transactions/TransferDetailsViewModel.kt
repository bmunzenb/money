package com.munzenberger.money.presentation.transactions

import androidx.lifecycle.ViewModel
import com.munzenberger.money.presentation.navigation.Route
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** The transfer details form, shown at [route]. */
class TransferDetailsViewModel(
    private val route: Route.TransferDetails,
) : ViewModel() {

    private val _state = MutableStateFlow(TransferDetailsUiState())
    val state: StateFlow<TransferDetailsUiState> = _state.asStateFlow()

    fun onNumberChange(number: String) {
        _state.update { it.copy(number = number) }
    }
}
