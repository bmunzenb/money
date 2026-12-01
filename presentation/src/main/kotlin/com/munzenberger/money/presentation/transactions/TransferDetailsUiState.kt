package com.munzenberger.money.presentation.transactions

import com.munzenberger.money.core.transaction.TransactionType
import com.munzenberger.money.data.api.account.Account
import com.munzenberger.money.data.api.transaction.TransactionStatusConstant
import com.munzenberger.money.data.api.transaction.TransferEntry
import com.munzenberger.money.presentation.state.LoadState
import com.munzenberger.money.presentation.state.SaveState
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
    /**
     * Why [account] should be shown as an error, or null if it shouldn't; only set once the user tries to save, and
     * cleared when another account is selected.
     */
    val accountError: TransferAccountError? = null,
    /**
     * Whether the transfer raises or lowers the balance of the transfer entry's account, the one whose register the
     * transfer was opened from: the type of the saved amount from that account once the transfer is loaded. That's the
     * opposite of the type from the transaction's account, since the entry's amount is from there.
     */
    val type: TransactionType = TransactionType.Decrease,
    /** The transfer's number, such as a check number: the saved number once the transfer is loaded. */
    val number: String = "",
    /**
     * The text in the amount field: once the transfer is loaded, the saved amount as entered for a transfer of [type],
     * so it isn't negative unless the user types it so. It may not be a valid amount while the user is typing.
     */
    val amountText: String = "",
    /**
     * Whether [amountText] should be shown as not a valid amount; only set once the user leaves the field or tries to
     * save.
     */
    val isAmountError: Boolean = false,
    /** The transfer entry's memo: the saved memo once the transfer is loaded. */
    val memo: String = "",
    /**
     * Whether the transfer has cleared the bank: whether it was saved as cleared once it's loaded. Not shown, or saved,
     * while it [isReconciled].
     */
    val isCleared: Boolean = false,
    val saveState: SaveState = SaveState.Idle,
) {
    /** Whether the transfer can be saved: once it's loaded, while it isn't already saving. */
    val canSave: Boolean
        get() = existingTransfer is LoadState.Loaded && saveState != SaveState.Saving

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

/** Why the transfer's account can't be saved. */
enum class TransferAccountError {
    /** No account is selected. */
    Missing,

    /** The account is the transfer's transaction's own account. */
    TransferToOwnAccount,
}
