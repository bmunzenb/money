package com.munzenberger.money.presentation.payees

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.munzenberger.money.core.payee.GetPayeeUseCase
import com.munzenberger.money.presentation.database.MoneyRepositoryController
import com.munzenberger.money.presentation.database.flow
import com.munzenberger.money.presentation.navigation.Navigator
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.state.toLoadStates
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** A payee's details, shown at [route]. */
class PayeeRegisterViewModel(
    private val route: Route.PayeeRegister,
    repositoryController: MoneyRepositoryController,
    getPayee: GetPayeeUseCase,
    private val navigator: Navigator,
) : ViewModel() {

    /**
     * Follows the route's payee in the open repository, and stays loading while none is open. It starts loading again
     * when another repository opens. A missing payee, such as one removed while its details are open, fails like a
     * failed read.
     */
    val state: StateFlow<PayeeRegisterUiState> = repositoryController
        .flow { repository -> getPayee(repository, route.payeeId).toLoadStates() }
        .map { PayeeRegisterUiState(payee = it) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(),
            initialValue = PayeeRegisterUiState(),
        )

    fun onPayeeSettingsClick() {
        if (!state.value.canOpenPayeeSettings) return
        navigator.navigate { add(Route.PayeeSettings(route.payeeId)) }
    }
}
