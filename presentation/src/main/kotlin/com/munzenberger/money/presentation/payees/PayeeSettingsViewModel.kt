package com.munzenberger.money.presentation.payees

import androidx.lifecycle.ViewModel
import com.munzenberger.money.presentation.navigation.Navigator
import com.munzenberger.money.presentation.navigation.Route
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * The payee form, shown at [route]. For [Route.PayeeSettings], it will edit that payee; for [Route.NewPayee], it will
 * add a new payee.
 */
class PayeeSettingsViewModel(
    // This screen's route, so going back only pops this screen, even after the user has left it.
    private val route: Route.PayeeFormRoute,
    private val navigator: Navigator,
) : ViewModel() {

    private val _state = MutableStateFlow(PayeeSettingsUiState())
    val state: StateFlow<PayeeSettingsUiState> = _state.asStateFlow()

    fun onNameChange(name: String) {
        _state.update { it.copy(name = name) }
    }

    fun onMemoChange(memo: String) {
        _state.update { it.copy(memo = memo) }
    }

    fun onBackClick() {
        navigator.back(from = route)
    }
}
