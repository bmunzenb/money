package com.munzenberger.money.presentation.transactions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.munzenberger.money.core.transaction.GetTransferEntryUseCase
import com.munzenberger.money.core.transaction.TransactionType
import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.account.Account
import com.munzenberger.money.data.api.transaction.TransactionStatusConstant
import com.munzenberger.money.presentation.database.MoneyRepositoryController
import com.munzenberger.money.presentation.database.flow
import com.munzenberger.money.presentation.database.resultFlow
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.state.LoadState
import com.munzenberger.money.presentation.state.loadedOrEmpty
import com.munzenberger.money.presentation.state.loadedOrNull
import com.munzenberger.money.presentation.state.toLoadState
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
        viewModelScope.launch {
            repositoryController.resultFlow { it.accounts }.collect { result ->
                val accounts = result.map { accounts -> accounts.sortedBy { it.name.lowercase() } }.toLoadState()
                _state.update { it.copy(accounts = accounts).withInitialAccount() }
            }
        }
        viewModelScope.launch { loadExistingTransfer() }
    }

    /**
     * Fills in the form from the saved transfer entry. It's read only once, so a later change to it doesn't overwrite
     * what the user has typed.
     */
    private suspend fun loadExistingTransfer() {
        val transfer = repositoryController.flow { getTransferEntry(it, route.transferEntryId) }.first().getOrNull()
            ?: return _state.update { it.copy(existingTransfer = LoadState.Error) }

        // The entry's amount is from the transaction's account, so it's negated for the transfer's account.
        val amount = -transfer.amount
        val type = TransactionType.of(amount)
        _state.update { state ->
            state.copy(
                existingTransfer = LoadState.Loaded(transfer),
                type = type,
                number = transfer.number.orEmpty(),
                amountText = (if (type == TransactionType.Decrease) -amount else amount).toString(asCurrency = false),
                isAmountError = false,
                memo = transfer.memo.orEmpty(),
                isCleared = transfer.status.value == TransactionStatusConstant.Cleared,
            ).withInitialAccount()
        }
    }

    /**
     * Selects the transfer entry's saved account, once both it and the accounts are loaded. Only while none is
     * selected, so a reload keeps the user's choice.
     */
    private fun TransferDetailsUiState.withInitialAccount(): TransferDetailsUiState {
        if (account != null) return this
        val accountId = existingTransfer.loadedOrNull?.accountId
        return copy(account = accounts.loadedOrEmpty.find { it.id == accountId })
    }

    /**
     * Selects [account]. A transfer cleared in one account hasn't cleared in another, so changing to another account
     * unchecks it, and changing back to the saved account puts back whether it was saved as cleared.
     */
    fun onAccountChange(account: Account) {
        _state.update { state ->
            if (account.id == state.account?.id) return@update state
            val savedTransfer = state.existingTransfer.loadedOrNull
            val isCleared = savedTransfer?.takeIf { it.accountId == account.id }
                ?.let { it.status.value == TransactionStatusConstant.Cleared }
                ?: false
            state.copy(account = account, isCleared = isCleared)
        }
    }

    fun onTypeChange(type: TransactionType) {
        _state.update { it.copy(type = type) }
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
