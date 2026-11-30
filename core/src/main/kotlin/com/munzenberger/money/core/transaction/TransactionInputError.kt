package com.munzenberger.money.core.transaction

/** Why a [TransactionInput] can't be saved. Each error is for a single field, or a single field of one entry. */
sealed interface TransactionInputError {
    data object MissingAccount : TransactionInputError

    /** The entry at [index] in [TransactionInput.entries] has no category or transfer account. */
    data class MissingEntryCategory(val index: Int) : TransactionInputError

    /** The entry at [index] in [TransactionInput.entries] has a blank amount, or one that isn't a valid amount. */
    data class InvalidEntryAmount(val index: Int) : TransactionInputError
}
