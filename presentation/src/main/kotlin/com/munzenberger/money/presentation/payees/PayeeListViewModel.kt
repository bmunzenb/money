package com.munzenberger.money.presentation.payees

import androidx.lifecycle.ViewModel
import com.munzenberger.money.core.payee.GetPayeesUseCase
import com.munzenberger.money.presentation.database.MoneyRepositoryController
import com.munzenberger.money.presentation.database.flow
import com.munzenberger.money.presentation.state.toLoadState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class PayeeListViewModel(
    repositoryController: MoneyRepositoryController,
    getPayees: GetPayeesUseCase,
) : ViewModel() {

    val state: Flow<PayeeListUiState> = repositoryController.flow { getPayees(it) }
        .map { PayeeListUiState(payees = it.toLoadState()) }

    fun onAddPayeeClick() {
        // Navigation to an add payee screen will go here once that route exists.
    }
}
