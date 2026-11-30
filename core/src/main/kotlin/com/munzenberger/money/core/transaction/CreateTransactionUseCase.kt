package com.munzenberger.money.core.transaction

import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.transaction.TransactionId

/**
 * Validates a [TransactionInput] and, if it's valid, adds it to the repository as a new, unreconciled transaction,
 * along with its entries. A new payee is added in the same transaction.
 */
class CreateTransactionUseCase {
    suspend operator fun invoke(repository: MoneyRepository, input: TransactionInput): SaveTransactionResult =
        repository.saveTransaction(input, TransactionId(), status = null) { add(it) }
}
