package com.munzenberger.money.core.transaction

import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.transaction.Transaction
import com.munzenberger.money.data.api.transaction.TransactionStatusConstant

/**
 * Validates a [TransactionInput] and, if it's valid, replaces `existingTransaction` in the repository with it. A
 * reconciled transaction stays reconciled while it's in the same account; otherwise, including a reconciled one moved
 * to another account, where it wasn't reconciled, it's cleared if the input is, or unreconciled otherwise. Its entries
 * are replaced with the input's, each with a new id. A new payee is added in the same transaction.
 */
class UpdateTransactionUseCase {
    suspend operator fun invoke(
        repository: MoneyRepository,
        existingTransaction: Transaction,
        input: TransactionInput,
    ): SaveTransactionResult {
        val isStillReconciled = existingTransaction.status.value == TransactionStatusConstant.Reconciled &&
            input.accountId == existingTransaction.accountId
        val status = if (isStillReconciled) TransactionStatusConstant.Reconciled else input.clearedStatus
        return repository.saveTransaction(input, existingTransaction.id, status) { transaction ->
            update(transaction)
            removeCategoryEntriesByTransactionId(transaction.id)
            removeTransferEntriesByTransactionId(transaction.id)
        }
    }
}
