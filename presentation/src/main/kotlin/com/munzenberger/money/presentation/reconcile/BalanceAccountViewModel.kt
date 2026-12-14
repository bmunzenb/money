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
            it.copy(
                startingBalance = startingBalance,
                isStartingBalanceError = it.isStartingBalanceError && !isValidAmount(startingBalance),
            )
        }
    }

    fun onStartingBalanceFocusLost() {
        _state.update {
            val formatted = formattedAmount(it.startingBalance)
            if (formatted == null) {
                it.copy(isStartingBalanceError = true)
            } else {
                it.copy(startingBalance = formatted, isStartingBalanceError = false)
            }
        }
    }

    fun onEndingBalanceChange(endingBalance: String) {
        _state.update {
            it.copy(
                endingBalance = endingBalance,
                isEndingBalanceError = it.isEndingBalanceError && !isValidAmount(endingBalance),
            )
        }
    }

    fun onEndingBalanceFocusLost() {
        _state.update {
            val formatted = formattedAmount(it.endingBalance)
            if (formatted == null) {
                it.copy(isEndingBalanceError = true)
            } else {
                it.copy(endingBalance = formatted, isEndingBalanceError = false)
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

// Blank text isn't an error while typing, so an error clears as soon as the field is emptied or becomes valid.
private fun isValidAmount(text: String) = text.isBlank() || Money.parseOrNull(text) != null

/** [text] reformatted as an amount, blank if it's blank, or null if it isn't a valid amount. */
private fun formattedAmount(text: String): String? =
    if (text.isBlank()) "" else Money.parseOrNull(text)?.toString(asCurrency = false)
