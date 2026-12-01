package com.munzenberger.money.presentation.transactions

import com.munzenberger.money.data.api.account.Account
import com.munzenberger.money.data.api.transaction.TransactionStatusConstant
import com.munzenberger.money.data.api.transaction.TransferEntry
import com.munzenberger.money.presentation.state.LoadState
import com.munzenberger.money.presentation.state.loadedOrNull

/** The transfer details form, for editing an existing transfer entry. */
data class TransferDetailsUiState(
    /**
     * The transfer entry being edited, as it was when the form was filled in from it. The fields can't be shown until
     * it's loaded.
     */
    val existingTransfer: LoadState<TransferEntry> = LoadState.Loading,
    /** The accounts the transfer entry can be in, sorted by name. */
    val accounts: LoadState<List<Account>> = LoadState.Loading,
    /**
     * The transfer entry's account, selected from [accounts]: the saved account once both it and the transfer are
     * loaded, or null until then.
     */
    val account: Account? = null,
    /** The transfer's number, such as a check number: the saved number once the transfer is loaded. */
    val number: String = "",
    /**
     * The text in the amount field: once the transfer is loaded, the saved amount as it changes the balance of the
     * transfer entry's account, the one whose register the transfer was opened from. That's the negation of the entry's
     * amount, which is from the transaction's account. It may not be a valid amount while the user is typing.
     */
    val amountText: String = "",
    /** Whether [amountText] should be shown as not a valid amount; only set once the user leaves the field. */
    val isAmountError: Boolean = false,
    /** The transfer entry's memo: the saved memo once the transfer is loaded. */
    val memo: String = "",
    /**
     * Whether the transfer has cleared the bank: whether it was saved as cleared once it's loaded. Not shown, or saved,
     * while it [isReconciled].
     */
    val isCleared: Boolean = false,
) {
    /**
     * Whether the transfer was reconciled and is still in the account it was reconciled in, so it stays reconciled when
     * it's saved, rather than taking [isCleared]. Moved to another account, it wasn't reconciled there.
     */
    val isReconciled: Boolean
        get() {
            val transfer = existingTransfer.loadedOrNull ?: return false
            val isSameAccount = account == null || account.id == transfer.accountId
            return transfer.status.value == TransactionStatusConstant.Reconciled && isSameAccount
        }
}
