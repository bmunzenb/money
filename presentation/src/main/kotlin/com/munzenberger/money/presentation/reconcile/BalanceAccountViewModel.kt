package com.munzenberger.money.presentation.reconcile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.munzenberger.money.core.reconcile.GetCurrentStatementUseCase
import com.munzenberger.money.presentation.database.MoneyRepositoryController
import com.munzenberger.money.presentation.database.flow
import com.munzenberger.money.presentation.navigation.Navigator
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.state.toLoadState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/** The balance account dialog, shown at [route], for the account with its [Route.BalanceAccount.accountId]. */
class BalanceAccountViewModel(
    // This screen's route, so going back only pops this screen.
    private val route: Route.BalanceAccount,
    private val repositoryController: MoneyRepositoryController,
    private val getCurrentStatement: GetCurrentStatementUseCase,
    private val navigator: Navigator,
) : ViewModel() {

    private val _state = MutableStateFlow(BalanceAccountUiState())
    val state: StateFlow<BalanceAccountUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch { loadStatement() }
    }

    /**
     * Reads the account's current statement from the open repository, waiting for one to open, and stays loading
     * until then, and fills in the fields from it. It's read only once, so a later change to the statement doesn't
     * overwrite what the user enters. A failed read, which the use case logs, is an error.
     */
    private suspend fun loadStatement() {
        val result = repositoryController
            .flow { repository -> flow { emit(getCurrentStatement(repository, route.accountId)) } }
            .first()
        _state.update {
            it.copy(currentStatement = result.toLoadState(), closingDate = result.getOrNull()?.closingDate)
        }
    }

    fun onClosingDateChange(date: LocalDate) {
        _state.update { it.copy(closingDate = date) }
    }

    fun onBackClick() {
        navigator.back(from = route)
    }
}
