package com.munzenberger.money.core.transaction

import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.payee.Payee
import com.munzenberger.money.data.api.transaction.CategoryEntry
import com.munzenberger.money.data.api.transaction.Transaction
import com.munzenberger.money.data.api.transaction.TransactionEntry
import com.munzenberger.money.data.api.transaction.TransactionId
import com.munzenberger.money.data.api.transaction.TransactionStatus
import com.munzenberger.money.data.api.transaction.TransferEntry
import kotlinx.datetime.LocalDate

/** A [TransactionInput] that's been validated: either the transaction to write, or why it can't be written. */
internal sealed interface ValidatedTransactionInput {
    /**
     * The transaction's values, ready to write, and [newPayee], the payee to add along with it, or null if the
     * transaction has an existing one or none. Its status isn't part of the input, so the transaction and its entries
     * are built once it's known, by [toTransaction] and [toEntries].
     */
    data class Valid(
        val accountId: AccountId,
        val payee: Payee?,
        val newPayee: Payee?,
        val date: LocalDate,
        val number: String?,
        val memo: String?,
        val entries: List<ValidEntry>,
    ) : ValidatedTransactionInput

    data class Invalid(val errors: Set<TransactionInputError>) : ValidatedTransactionInput
}

/** An entry's values, ready to write: its [amount] is signed for the transaction's type, and blank text is null. */
internal data class ValidEntry(
    val target: TransactionEntryTarget,
    val amount: Money,
    val memo: String?,
    /** The transfer's number, or null for a category or a transfer without one. */
    val transferNumber: String?,
    /** The transfer's status, or null for a category or a new transfer, which gets the new transfer status. */
    val transferStatus: TransactionStatus?,
)

/**
 * Validates this input and, if it's valid, turns it into the values to write: text is trimmed, and blank optional
 * values are left out. A payee named in [TransactionInput.payeeName] that isn't an existing payee becomes a new one for
 * the transaction. Each entry's amount is negated for a [TransactionType.Decrease], since the repository stores how
 * much each entry changes the account's balance by. A transaction needs at least one entry, an entry can't transfer to
 * or from the transaction's own account, and the entries' total must fit in a [Money].
 */
internal fun TransactionInput.validate(): ValidatedTransactionInput {
    val amounts = entries.map { it.signedAmountOrNull(type) }
    val errors = errors(amounts)
    if (errors.isNotEmpty() || accountId == null) return ValidatedTransactionInput.Invalid(errors)

    val newPayee = payeeName.trim()
        .takeIf { payee == null && it.isNotEmpty() }
        ?.let { Payee(name = it) }

    val validEntries = entries.mapIndexed { index, entry ->
        val amount = checkNotNull(amounts[index])
        val target = checkNotNull(entry.target)
        // The saved transfer's number and status only carry over while the entry still transfers to its account.
        val savedTransfer = entry.savedTransfer?.takeIf {
            target is TransactionEntryTarget.Transfer && target.accountId == it.accountId
        }
        ValidEntry(
            target = target,
            amount = amount,
            memo = entry.memo.trim().ifEmpty { null },
            transferNumber = savedTransfer?.number,
            transferStatus = savedTransfer?.status,
        )
    }

    return ValidatedTransactionInput.Valid(
        accountId = accountId,
        payee = payee ?: newPayee,
        newPayee = newPayee,
        date = date,
        number = number.trim().ifEmpty { null },
        memo = memo.trim().ifEmpty { null },
        entries = validEntries,
    )
}

/**
 * Why this input can't be saved, as [CreateTransactionUseCase] and [UpdateTransactionUseCase] check it, or empty if it
 * can. For checking the input before it's saved, such as a form's split before its dialog closes.
 */
fun TransactionInput.validationErrors(): Set<TransactionInputError> =
    (validate() as? ValidatedTransactionInput.Invalid)?.errors.orEmpty()

/** Why this input can't be saved, given its entries' [amounts] as [signedAmountOrNull] gives them. */
private fun TransactionInput.errors(amounts: List<Money?>): Set<TransactionInputError> = buildSet {
    if (accountId == null) add(TransactionInputError.MissingAccount)
    if (entries.isEmpty()) add(TransactionInputError.NoEntries)
    entries.forEachIndexed { index, entry ->
        val target = entry.target
        if (target == null) add(TransactionInputError.MissingEntryCategory(index))
        if (target is TransactionEntryTarget.Transfer && target.accountId == accountId) {
            add(TransactionInputError.TransferToOwnAccount(index))
        }
        if (amounts[index] == null) add(TransactionInputError.InvalidEntryAmount(index))
    }
    // The total is only checked once every amount is valid, since there's no total until then.
    val validAmounts = amounts.filterNotNull()
    if (validAmounts.size == amounts.size && validAmounts.totalOrNull() == null) {
        add(TransactionInputError.TotalOutOfRange)
    }
}

/**
 * This entry's amount, signed for a transaction of [type], or null if it isn't a valid amount. Amounts are negated to
 * be shown, such as a decrease's when it's edited and any below zero in the register, so one that can't be negated, the
 * smallest [Money], isn't valid either.
 */
private fun TransactionInput.Entry.signedAmountOrNull(type: TransactionType): Money? {
    val parsed = Money.parseOrNull(amount)?.takeIf { it.isNegatable } ?: return null
    return if (type == TransactionType.Decrease) -parsed else parsed
}

/** The sum of these amounts, or null if it's too large to fit in a [Money], or can't be negated. */
private fun List<Money>.totalOrNull(): Money? =
    try {
        fold(Money(0), Money::plus).takeIf { it.isNegatable }
    } catch (_: ArithmeticException) {
        null
    }

/** Whether this amount can be negated: every value but [Long.MIN_VALUE] can. */
internal val Money.isNegatable: Boolean
    get() = value != Long.MIN_VALUE

/** The transaction with [transactionId] and [status]. */
internal fun ValidatedTransactionInput.Valid.toTransaction(
    transactionId: TransactionId,
    status: TransactionStatus,
) = Transaction(
    id = transactionId,
    accountId = accountId,
    payeeId = payee?.id,
    date = date,
    number = number,
    memo = memo,
    status = status,
)

/**
 * The entries of the transaction with [transactionId], in order, each with a new id. A transfer without a status gets
 * [newTransferStatus].
 */
internal fun ValidatedTransactionInput.Valid.toEntries(
    transactionId: TransactionId,
    newTransferStatus: TransactionStatus,
): List<TransactionEntry> = entries.mapIndexed { index, entry ->
    when (val target = entry.target) {
        is TransactionEntryTarget.Category -> CategoryEntry(
            transactionId = transactionId,
            categoryId = target.categoryId,
            amount = entry.amount,
            memo = entry.memo,
            orderInTransaction = index,
        )
        is TransactionEntryTarget.Transfer -> TransferEntry(
            transactionId = transactionId,
            accountId = target.accountId,
            amount = entry.amount,
            number = entry.transferNumber,
            memo = entry.memo,
            status = entry.transferStatus ?: newTransferStatus,
            orderInTransaction = index,
        )
    }
}
