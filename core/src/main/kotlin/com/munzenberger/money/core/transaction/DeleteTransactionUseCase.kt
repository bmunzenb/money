package com.munzenberger.money.core.transaction

import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.transaction.TransactionId
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.coroutines.cancellation.CancellationException

private val logger = Logger.getLogger("com.munzenberger.money.core.transaction.DeleteTransactionUseCase")

/**
 * Removes the transaction with a [TransactionId] from the repository, along with its category and transfer entries, in
 * a single transaction. The entries are removed first, since they refer to the transaction.
 *
 * Returns a failure, which is logged, if it couldn't be removed; nothing is removed then.
 */
class DeleteTransactionUseCase {
    suspend operator fun invoke(repository: MoneyRepository, transactionId: TransactionId): Result<Unit> =
        try {
            repository.transaction {
                removeCategoryEntriesByTransactionId(transactionId)
                removeTransferEntriesByTransactionId(transactionId)
                removeById(transactionId)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            logger.log(Level.WARNING, "Failed to delete the transaction", e)
            Result.failure(e)
        }
}
