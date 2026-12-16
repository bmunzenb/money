package com.munzenberger.money.data.api.reconcile

import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.payee.PayeeId
import com.munzenberger.money.data.api.transaction.TransactionEntry
import com.munzenberger.money.data.api.transaction.TransactionId
import com.munzenberger.money.data.api.transaction.TransactionStatus
import com.munzenberger.money.data.api.transaction.TransferEntryId
import kotlinx.datetime.LocalDate

/** A transaction or transfer in an account that isn't reconciled yet, for marking it cleared against a statement. */
sealed class ReconciliationEntry {
    /** The transaction this entry is, or for a [Transfer], the transaction it's part of. */
    abstract val transactionId: TransactionId
    abstract val date: LocalDate
    abstract val number: String?
    abstract val payeeId: PayeeId?
    abstract val payeeName: String?
    abstract val memo: String?

    /**
     * The amount this entry changes the account's balance by, from the account's view; see [TransactionEntry.amount].
     * A [Transfer]'s is the negation of its transfer entry's amount, which is from its parent transaction's account's
     * view.
     */
    abstract val amount: Money
    abstract val status: TransactionStatus

    /** One of the account's own transactions. */
    data class Transaction(
        override val transactionId: TransactionId,
        override val date: LocalDate,
        override val number: String?,
        override val payeeId: PayeeId?,
        override val payeeName: String?,
        override val memo: String?,
        override val amount: Money,
        override val status: TransactionStatus,
    ) : ReconciliationEntry()

    /** A transfer entry of another account's transaction that moves money into or out of the account. */
    data class Transfer(
        val transferEntryId: TransferEntryId,
        override val transactionId: TransactionId,
        override val date: LocalDate,
        override val number: String?,
        override val payeeId: PayeeId?,
        override val payeeName: String?,
        override val memo: String?,
        override val amount: Money,
        override val status: TransactionStatus,
        /** The account of the transaction this transfer is part of. */
        val accountId: AccountId,
        val accountName: String,
    ) : ReconciliationEntry()
}
