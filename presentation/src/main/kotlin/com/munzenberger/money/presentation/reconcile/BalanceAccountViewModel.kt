package com.munzenberger.money.presentation.reconcile

import androidx.lifecycle.ViewModel
import com.munzenberger.money.presentation.navigation.Navigator
import com.munzenberger.money.presentation.navigation.Route
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The balance account dialog, shown at [route], for the account with its [Route.BalanceAccount.accountId]. */
class BalanceAccountViewModel(
    // This screen's route, so going back only pops this screen.
    private val route: Route.BalanceAccount,
    private val navigator: Navigator,
) : ViewModel() {

    private val _state = MutableStateFlow(BalanceAccountUiState())
    val state: StateFlow<BalanceAccountUiState> = _state.asStateFlow()

    fun onBackClick() {
        navigator.back(from = route)
    }
}
