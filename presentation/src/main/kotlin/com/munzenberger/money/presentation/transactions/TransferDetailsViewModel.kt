package com.munzenberger.money.presentation.transactions

import androidx.lifecycle.ViewModel
import com.munzenberger.money.presentation.navigation.Route
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The transfer details form, shown at [route]. */
class TransferDetailsViewModel(
    private val route: Route.TransferDetails,
) : ViewModel() {

    private val _state = MutableStateFlow(TransferDetailsUiState)
    val state: StateFlow<TransferDetailsUiState> = _state.asStateFlow()
}
