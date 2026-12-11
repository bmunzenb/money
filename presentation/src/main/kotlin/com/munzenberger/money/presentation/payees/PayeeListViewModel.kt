package com.munzenberger.money.presentation.payees

import androidx.lifecycle.ViewModel
import com.munzenberger.money.core.payee.GetPayeesUseCase
import com.munzenberger.money.data.api.payee.Payee
import com.munzenberger.money.presentation.database.MoneyRepositoryController
import com.munzenberger.money.presentation.database.flow
import com.munzenberger.money.presentation.navigation.Navigator
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.state.toLoadState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class PayeeListViewModel(
    repositoryController: MoneyRepositoryController,
    getPayees: GetPayeesUseCase,
    private val navigator: Navigator,
) : ViewModel() {

    val state: Flow<PayeeListUiState> = repositoryController.flow { getPayees(it) }
        .map { PayeeListUiState(payees = it.toLoadState()) }

    fun onAddPayeeClick() {
        navigator.navigate { add(Route.NewPayee) }
    }

    fun onPayeeClick(payee: Payee) {
        navigator.navigate { add(Route.PayeeRegister(payee.id)) }
    }

    fun onPayeeSettingsClick(payee: Payee) {
        navigator.navigate { add(Route.PayeeSettings(payee.id)) }
    }
}
