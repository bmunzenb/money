package com.munzenberger.money.core.transaction

import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.transaction.TransactionId
import com.munzenberger.money.data.api.transaction.TransactionStatus

/**
 * Validates a [TransactionInput] and, if it's valid, replaces the existing transaction with [TransactionId] in the
 * repository with it, with `status`. Its entries are replaced with the input's, each with a new id. A new payee is
 * added in the same transaction.
 */
class UpdateTransactionUseCase {
    suspend operator fun invoke(
        repository: MoneyRepository,
        transactionId: TransactionId,
        input: TransactionInput,
        status: TransactionStatus,
    ): SaveTransactionResult =
        repository.saveTransaction(input, transactionId, status) { transaction ->
            update(transaction)
            removeCategoryEntriesByTransactionId(transaction.id)
            removeTransferEntriesByTransactionId(transaction.id)
        }
}
