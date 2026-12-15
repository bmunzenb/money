package com.munzenberger.money.presentation.reconcile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.munzenberger.money.core.account.GetAccountUseCase
import com.munzenberger.money.core.reconcile.CurrentStatement
import com.munzenberger.money.core.reconcile.GetCurrentStatementUseCase
import com.munzenberger.money.data.api.Money
import com.munzenberger.money.presentation.database.MoneyRepositoryController
import com.munzenberger.money.presentation.database.flow
import com.munzenberger.money.presentation.navigation.Navigator
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.register.registerBalance
import com.munzenberger.money.presentation.register.showsBalanceOwed
import com.munzenberger.money.presentation.state.LoadState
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
    private val getAccount: GetAccountUseCase,
    private val getCurrentStatement: GetCurrentStatementUseCase,
    private val navigator: Navigator,
) : ViewModel() {

    private val _state = MutableStateFlow(BalanceAccountUiState())
    val state: StateFlow<BalanceAccountUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch { loadStatement() }
    }

    /**
     * Reads the account and its current statement from the open repository, waiting for one to open, and stays loading
     * until then, and fills in the fields from them. They're read only once, so a later change to the statement doesn't
     * overwrite what the user enters. The account is needed too, to show a liability's balances as the amount owed;
     * without it, the balances' signs aren't known, so the statement counts as not loaded. A failed read, which the use
     * cases log, is an error.
     */
    private suspend fun loadStatement() {
        val [account, statement] = repositoryController
            .flow { repository ->
                flow {
                    val account = getAccount(repository, route.accountId).first().getOrNull()
                    emit(account to getCurrentStatement(repository, route.accountId).getOrNull())
                }
            }
            .first()

        _state.update {
            if (account == null || statement == null) {
                it.copy(currentStatement = LoadState.Error)
            } else {
                it.filledInFrom(statement, account.showsBalanceOwed)
            }
        }
    }

    fun onClosingDateChange(date: LocalDate) {
        _state.update { it.copy(closingDate = date) }
    }

    fun onStartingBalanceChange(startingBalance: String) {
        _state.update {
            // Clear the error as soon as the text becomes valid, but don't show one while still typing.
            it.copy(
                startingBalance = startingBalance,
                isStartingBalanceError = it.isStartingBalanceError &&
                    startingBalance.isNotBlank() && Money.parseOrNull(startingBalance) == null,
            )
        }
    }

    fun onStartingBalanceFocusLost() {
        _state.update {
            val money = Money.parseOrNull(it.startingBalance)
            when {
                it.startingBalance.isBlank() -> it.copy(startingBalance = "", isStartingBalanceError = false)
                money == null -> it.copy(isStartingBalanceError = true)
                else -> it.copy(startingBalance = money.toString(asCurrency = false), isStartingBalanceError = false)
            }
        }
    }

    fun onEndingBalanceChange(endingBalance: String) {
        _state.update {
            // Clear the error as soon as the text becomes valid, but don't show one while still typing.
            it.copy(
                endingBalance = endingBalance,
                isEndingBalanceError = it.isEndingBalanceError &&
                    endingBalance.isNotBlank() && Money.parseOrNull(endingBalance) == null,
            )
        }
    }

    fun onEndingBalanceFocusLost() {
        _state.update {
            val money = Money.parseOrNull(it.endingBalance)
            when {
                it.endingBalance.isBlank() -> it.copy(endingBalance = "", isEndingBalanceError = false)
                money == null -> it.copy(isEndingBalanceError = true)
                else -> it.copy(endingBalance = money.toString(asCurrency = false), isEndingBalanceError = false)
            }
        }
    }

    fun onBackClick() {
        navigator.back(from = route)
    }
}

/**
 * Fills in the fields from [statement], the current statement as it was read. A liability's balances are the amount
 * owed, as the register shows them, when [showsBalanceOwed] is true.
 */
private fun BalanceAccountUiState.filledInFrom(statement: CurrentStatement, showsBalanceOwed: Boolean) = copy(
    currentStatement = LoadState.Loaded(statement),
    showsBalanceOwed = showsBalanceOwed,
    closingDate = statement.closingDate,
    startingBalance = statement.startingBalance.registerBalance(showsBalanceOwed).toString(asCurrency = false),
    endingBalance = statement.endingBalance?.registerBalance(showsBalanceOwed)?.toString(asCurrency = false).orEmpty(),
)

