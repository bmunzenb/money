package com.munzenberger.money.presentation.transactions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.munzenberger.money.core.transaction.GetTransferEntryUseCase
import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.transaction.TransactionStatusConstant
import com.munzenberger.money.presentation.database.MoneyRepositoryController
import com.munzenberger.money.presentation.database.flow
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.state.LoadState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The transfer details form, shown at [route], which edits the existing transfer entry it names. */
class TransferDetailsViewModel(
    private val route: Route.TransferDetails,
    private val repositoryController: MoneyRepositoryController,
    private val getTransferEntry: GetTransferEntryUseCase,
) : ViewModel() {

    private val _state = MutableStateFlow(TransferDetailsUiState())
    val state: StateFlow<TransferDetailsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch { loadExistingTransfer() }
    }

    /**
     * Fills in the form from the saved transfer entry. It's read only once, so a later change to it doesn't overwrite
     * what the user has typed.
     */
    private suspend fun loadExistingTransfer() {
        val transfer = repositoryController.flow { getTransferEntry(it, route.transferEntryId) }.first().getOrNull()
            ?: return _state.update { it.copy(existingTransfer = LoadState.Error) }

        _state.update { state ->
            state.copy(
                existingTransfer = LoadState.Loaded(transfer),
                number = transfer.number.orEmpty(),
                // The entry's amount is from the transaction's account, so it's negated for the transfer's account.
                amountText = (-transfer.amount).toString(asCurrency = false),
                isAmountError = false,
                memo = transfer.memo.orEmpty(),
                isCleared = transfer.status.value == TransactionStatusConstant.Cleared,
            )
        }
    }

    fun onNumberChange(number: String) {
        _state.update { it.copy(number = number) }
    }

    fun onMemoChange(memo: String) {
        _state.update { it.copy(memo = memo) }
    }

    fun onClearedChange(isCleared: Boolean) {
        _state.update { it.copy(isCleared = isCleared) }
    }

    fun onAmountChange(amountText: String) {
        _state.update {
            // Clear the error as soon as the text becomes valid, but don't show one while still typing.
            it.copy(
                amountText = amountText,
                isAmountError = it.isAmountError && amountText.isNotBlank() && Money.parseOrNull(amountText) == null,
            )
        }
    }

    /**
     * Checks the amount once the user leaves its field: a valid amount is reformatted, such as "1234.5" to "1,234.50",
     * text that isn't one is shown as an error, and a blank amount is cleared.
     */
    fun onAmountFocusLost() {
        _state.update { state ->
            val amount = Money.parseOrNull(state.amountText)
            when {
                state.amountText.isBlank() -> state.copy(amountText = "", isAmountError = false)
                amount == null -> state.copy(isAmountError = true)
                else -> state.copy(amountText = amount.toString(asCurrency = false), isAmountError = false)
            }
        }
    }
}
