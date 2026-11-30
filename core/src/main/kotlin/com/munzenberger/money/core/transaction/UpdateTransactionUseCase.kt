package com.munzenberger.money.core.transaction

import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.transaction.Transaction

/**
 * Validates a [TransactionInput] and, if it's valid, replaces `existingTransaction` in the repository with it. It keeps
 * the existing transaction's status while it stays in the same account; moved to another account, it's unreconciled,
 * since it wasn't reconciled there. Its entries are replaced with the input's, each with a new id. A new payee is added
 * in the same transaction.
 */
class UpdateTransactionUseCase {
    suspend operator fun invoke(
        repository: MoneyRepository,
        existingTransaction: Transaction,
        input: TransactionInput,
    ): SaveTransactionResult {
        val status = existingTransaction.status.takeIf { input.accountId == existingTransaction.accountId }
        return repository.saveTransaction(input, existingTransaction.id, status) { transaction ->
            update(transaction)
            removeCategoryEntriesByTransactionId(transaction.id)
            removeTransferEntriesByTransactionId(transaction.id)
        }
    }
}
