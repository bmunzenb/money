package com.munzenberger.money.core.transaction

sealed interface SaveTransactionResult {
    data class Success(val transaction: TransactionWithEntries) : SaveTransactionResult

    /** The input failed validation, so nothing was written. */
    data class Invalid(val errors: Set<TransactionInputError>) : SaveTransactionResult

    /** The input was valid, but the transaction couldn't be written. */
    data class Failure(val cause: Throwable) : SaveTransactionResult
}
