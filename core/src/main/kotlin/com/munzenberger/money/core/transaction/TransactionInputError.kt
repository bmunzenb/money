package com.munzenberger.money.core.transaction

/**
 * Why a [TransactionInput] can't be saved. Each error is for a single field, a single field of one entry, or, for
 * [NoEntries], the split as a whole.
 */
sealed interface TransactionInputError {
    data object MissingAccount : TransactionInputError

    /** The entry at [index] in [TransactionInput.entries] has no category or transfer account. */
    data class MissingEntryCategory(val index: Int) : TransactionInputError

    /** The entry at [index] in [TransactionInput.entries] has a blank amount, or one that isn't a valid amount. */
    data class InvalidEntryAmount(val index: Int) : TransactionInputError

    /** The entry at [index] in [TransactionInput.entries] transfers to or from the transaction's own account. */
    data class TransferToOwnAccount(val index: Int) : TransactionInputError

    /** The transaction has no entries, so it has no amount or category. */
    data object NoEntries : TransactionInputError
}
