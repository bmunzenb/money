package com.munzenberger.money.core.transaction

import com.munzenberger.money.data.api.EntityNotFoundException
import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.transaction.TransactionStatusConstant
import com.munzenberger.money.data.api.transaction.TransferEntry
import kotlinx.coroutines.flow.first
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.coroutines.cancellation.CancellationException

private val logger = Logger.getLogger("com.munzenberger.money.core.transaction.UpdateTransferUseCase")

/**
 * Validates a [TransferInput] and, if it's valid, replaces `existingTransfer` in the repository with it, keeping its
 * id, transaction, and place in the transaction's split. Text is trimmed, and a blank number or memo is saved as none.
 *
 * The input's amount is from the transfer's account, so it's negated for the entry, whose amount is from the
 * transaction's account. A transfer can't be to or from its transaction's own account.
 *
 * A reconciled transfer stays reconciled while it's in the same account; otherwise, including a reconciled one moved to
 * another account, where it wasn't reconciled, it's cleared if the input is, or unreconciled otherwise.
 */
class UpdateTransferUseCase {
    suspend operator fun invoke(
        repository: MoneyRepository,
        existingTransfer: TransferEntry,
        input: TransferInput,
    ): UpdateTransferResult = try {
        val transactionAccountId = repository.transactionById(existingTransfer.transactionId).first()?.accountId
            ?: throw EntityNotFoundException("No transaction with id ${existingTransfer.transactionId.value}")

        val amount = input.entryAmountOrNull()
        val errors = input.errors(amount, transactionAccountId)
        if (errors.isNotEmpty() || input.accountId == null || amount == null) {
            UpdateTransferResult.Invalid(errors)
        } else {
            val isStillReconciled = existingTransfer.status.value == TransactionStatusConstant.Reconciled &&
                input.accountId == existingTransfer.accountId
            val statusConstant = when {
                isStillReconciled -> TransactionStatusConstant.Reconciled
                input.isCleared -> TransactionStatusConstant.Cleared
                else -> TransactionStatusConstant.Unreconciled
            }
            val status = repository.transactionStatuses.first().first { it.value == statusConstant }
            val transfer = existingTransfer.copy(
                accountId = input.accountId,
                amount = amount,
                number = input.number.trim().ifEmpty { null },
                memo = input.memo.trim().ifEmpty { null },
                status = status,
            )
            repository.transaction { update(transfer) }
            UpdateTransferResult.Success(transfer)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
        logger.log(Level.WARNING, "Failed to update the transfer", e)
        UpdateTransferResult.Failure(e)
    }
}

/** Why this input can't be saved, given its entry [amount] as [entryAmountOrNull] gives it. */
private fun TransferInput.errors(amount: Money?, transactionAccountId: AccountId): Set<TransferInputError> = buildSet {
    if (accountId == null) add(TransferInputError.MissingAccount)
    if (accountId == transactionAccountId) add(TransferInputError.TransferToOwnAccount)
    if (amount == null) add(TransferInputError.InvalidAmount)
}

/**
 * The amount to save for the entry, from the transaction's account, or null if the input's isn't a valid amount. The
 * input's amount is from the transfer's account, so an [TransactionType.Increase] there is negative for the entry.
 * Amounts are negated to be shown, so one that can't be negated, the smallest [Money], isn't valid either.
 */
private fun TransferInput.entryAmountOrNull(): Money? {
    val parsed = Money.parseOrNull(amount)?.takeIf { it.value != Long.MIN_VALUE } ?: return null
    return if (type == TransactionType.Increase) -parsed else parsed
}
