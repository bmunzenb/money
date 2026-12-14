package com.munzenberger.money.presentation.payees

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.munzenberger.money.core.payee.GetPayeeUseCase
import com.munzenberger.money.core.register.GetPayeeRegisterUseCase
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.category.CategoryId
import com.munzenberger.money.data.api.transaction.TransactionId
import com.munzenberger.money.presentation.database.MoneyRepositoryController
import com.munzenberger.money.presentation.database.flow
import com.munzenberger.money.presentation.navigation.Navigator
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.state.LoadState
import com.munzenberger.money.presentation.state.toLoadStates
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn

/** A payee's details, shown at [route]. */
class PayeeRegisterViewModel(
    private val route: Route.PayeeRegister,
    repositoryController: MoneyRepositoryController,
    getPayee: GetPayeeUseCase,
    getPayeeRegister: GetPayeeRegisterUseCase,
    private val navigator: Navigator,
) : ViewModel() {

    // Loading until the first payee arrives, so one of payee and register loading doesn't hold back the other, since
    // combine waits for all of its flows to emit.
    private val payee = repositoryController
        .flow { repository -> getPayee(repository, route.payeeId).toLoadStates() }
        .onStart { emit(LoadState.Loading) }

    // Loading until the first entries arrive, like the payee.
    private val register = repositoryController
        .flow { repository -> getPayeeRegister(repository, route.payeeId).toLoadStates() }
        .onStart { emit(LoadState.Loading) }

    /**
     * Follows the route's payee in the open repository, and stays loading while none is open. It starts loading again
     * when another repository opens. A missing payee, such as one removed while its details are open, fails like a
     * failed read.
     *
     * The register follows the payee's register entries in the same way. A missing payee's register has no entries.
     */
    val state: StateFlow<PayeeRegisterUiState> = combine(payee, register) { payee, register ->
        PayeeRegisterUiState(payee = payee, register = register)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(),
        initialValue = PayeeRegisterUiState(),
    )

    fun onPayeeSettingsClick() {
        if (!state.value.canOpenPayeeSettings) return
        navigator.navigate { add(Route.PayeeSettings(route.payeeId)) }
    }

    fun onTransactionClick(transactionId: TransactionId) {
        navigator.navigate { add(Route.TransactionDetails(transactionId)) }
    }

    /** Opens the register of the account with [accountId], such as an entry's account. */
    fun onAccountClick(accountId: AccountId) {
        navigator.navigate { add(Route.AccountRegister(accountId)) }
    }

    /** Opens the register of the category with [categoryId], such as the category of a transaction's only entry. */
    fun onCategoryClick(categoryId: CategoryId) {
        navigator.navigate { add(Route.CategoryRegister(categoryId)) }
    }
}
