package com.munzenberger.money.core.transaction

/**
 * Why a [TransactionInput] can't be saved. Each error is for a single field, a single field of one entry, or, for
 * [NoEntries] and [TotalOutOfRange], the split as a whole.
 */
sealed interface TransactionInputError {
    data object MissingAccount : TransactionInputError

    /** The entry at [index] in [TransactionInput.entries] has no category or transfer account. */
    data class MissingEntryCategory(val index: Int) : TransactionInputError

    /**
     * The entry at [index] in [TransactionInput.entries] has a blank amount, one that isn't a valid amount, or one too
     * large to fit in a [com.munzenberger.money.data.api.Money] once negated.
     */
    data class InvalidEntryAmount(val index: Int) : TransactionInputError

    /** The entry at [index] in [TransactionInput.entries] transfers to or from the transaction's own account. */
    data class TransferToOwnAccount(val index: Int) : TransactionInputError

    /** The transaction has no entries, so it has no amount or category. */
    data object NoEntries : TransactionInputError

    /**
     * The entries' amounts are each valid, but their total is too large to fit in a
     * [com.munzenberger.money.data.api.Money], or to negate, so the transaction's amount couldn't be shown.
     */
    data object TotalOutOfRange : TransactionInputError
}
