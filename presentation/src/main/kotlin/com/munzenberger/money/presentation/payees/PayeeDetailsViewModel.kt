package com.munzenberger.money.presentation.payees

import androidx.lifecycle.ViewModel
import com.munzenberger.money.presentation.navigation.Route
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A payee's details, shown at [route]. */
class PayeeDetailsViewModel(
    // The route's payee isn't loaded yet, so the route isn't used yet.
    @Suppress("UnusedPrivateProperty")
    private val route: Route.PayeeDetails,
) : ViewModel() {

    private val _state = MutableStateFlow(PayeeDetailsUiState)
    val state: StateFlow<PayeeDetailsUiState> = _state.asStateFlow()
}
