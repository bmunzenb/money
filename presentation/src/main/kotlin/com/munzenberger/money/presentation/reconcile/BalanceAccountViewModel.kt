package com.munzenberger.money.presentation.reconcile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.munzenberger.money.core.reconcile.CurrentStatement
import com.munzenberger.money.core.reconcile.GetCurrentStatementUseCase
import com.munzenberger.money.data.api.Money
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
        _state.update { state ->
            val statement = result.getOrNull()
            val filledIn = statement?.let(state::filledInFrom) ?: state
            filledIn.copy(currentStatement = result.toLoadState())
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

/** Fills in the fields from [statement], the current statement as it was read. */
private fun BalanceAccountUiState.filledInFrom(statement: CurrentStatement) = copy(
    closingDate = statement.closingDate,
    startingBalance = statement.startingBalance.toString(asCurrency = false),
    endingBalance = statement.endingBalance?.toString(asCurrency = false).orEmpty(),
)

// Blank text isn't an error while typing, so an error clears as soon as the field is emptied or becomes valid.
private fun isValidAmount(text: String) = text.isBlank() || Money.parseOrNull(text) != null

/** [text] reformatted as an amount, blank if it's blank, or null if it isn't a valid amount. */
private fun formattedAmount(text: String): String? =
    if (text.isBlank()) "" else Money.parseOrNull(text)?.toString(asCurrency = false)
