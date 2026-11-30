package com.munzenberger.money.core.transaction

import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.MoneyWriter
import com.munzenberger.money.data.api.transaction.CategoryEntry
import com.munzenberger.money.data.api.transaction.Transaction
import com.munzenberger.money.data.api.transaction.TransactionId
import com.munzenberger.money.data.api.transaction.TransactionStatus
import com.munzenberger.money.data.api.transaction.TransactionStatusConstant
import com.munzenberger.money.data.api.transaction.TransferEntry
import kotlinx.coroutines.flow.first
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.coroutines.cancellation.CancellationException

private val logger = Logger.getLogger("com.munzenberger.money.core.transaction.SaveTransaction")

/**
 * Validates [input] and, if it's valid, writes it to this repository as the transaction with [transactionId], with
 * [status], or unreconciled if it's null, along with its entries. A new transfer starts unreconciled.
 *
 * [write] writes the transaction, and clears any entries it had; a new payee named in [input] is added before it, and
 * the entries after it, in the same transaction.
 */
internal suspend fun MoneyRepository.saveTransaction(
    input: TransactionInput,
    transactionId: TransactionId,
    status: TransactionStatus?,
    write: MoneyWriter.(Transaction) -> Unit,
): SaveTransactionResult {
    val valid = when (val validated = input.validate()) {
        is ValidatedTransactionInput.Invalid -> return SaveTransactionResult.Invalid(validated.errors)
        is ValidatedTransactionInput.Valid -> validated
    }

    return try {
        val unreconciled = transactionStatuses.first().first { it.value == TransactionStatusConstant.Unreconciled }
        val transaction = valid.toTransaction(transactionId, status ?: unreconciled)
        val entries = valid.toEntries(transactionId, newTransferStatus = unreconciled)
        transaction {
            valid.newPayee?.let { add(it) }
            write(transaction)
            entries.forEach { entry ->
                when (entry) {
                    is CategoryEntry -> add(entry)
                    is TransferEntry -> add(entry)
                }
            }
        }
        SaveTransactionResult.Success(TransactionWithEntries(transaction, entries))
    } catch (e: CancellationException) {
        throw e
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
        logger.log(Level.WARNING, "Failed to save the transaction", e)
        SaveTransactionResult.Failure(e)
    }
}
