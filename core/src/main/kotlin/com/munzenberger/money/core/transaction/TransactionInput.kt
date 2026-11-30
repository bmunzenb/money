package com.munzenberger.money.core.transaction

import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.category.CategoryId
import com.munzenberger.money.data.api.payee.Payee
import com.munzenberger.money.data.api.transaction.TransactionStatus
import com.munzenberger.money.data.api.transaction.TransactionStatusConstant
import kotlinx.datetime.LocalDate

/** The values entered for a transaction, as typed into the form. */
data class TransactionInput(
    /** The account the transaction is in, or null if none is chosen. */
    val accountId: AccountId?,
    /** The payee's name: an existing payee's name, a new one, or blank for none. */
    val payeeName: String,
    /** The existing payee to use, or null to add a payee named [payeeName] (if it isn't blank). */
    val payee: Payee?,
    val date: LocalDate,
    /** Whether the transaction raises or lowers the account's balance, which gives its entries' amounts their sign. */
    val type: TransactionType,
    val number: String,
    val memo: String,
    /**
     * Whether the transaction has cleared the bank. A reconciled transaction stays reconciled while it's in the same
     * account, whatever this is, since only reconciling it against a statement changes that.
     */
    val isCleared: Boolean,
    /** The transaction's split, in order. */
    val entries: List<Entry>,
) {
    /** One line of a transaction's split, as typed into the form. */
    data class Entry(
        /** The category or transfer account the entry is assigned to, or null if none is chosen. */
        val target: TransactionEntryTarget?,
        /** The amount, as a positive amount; the transaction's [TransactionType] gives the sign. */
        val amount: String,
        val memo: String,
        /**
         * The transfer this entry was saved as, or null for a new entry or one saved with a category. Its number and
         * status are kept while the entry still transfers to its account; otherwise the entry is saved as a new
         * transfer, unreconciled and without a number, since a status belongs to the account it was reconciled in.
         */
        val savedTransfer: SavedTransfer? = null,
    )
}

/** A transfer as it was saved: to [accountId], with its [number] and [status]. */
data class SavedTransfer(
    val accountId: AccountId,
    val number: String?,
    val status: TransactionStatus,
)

/** What a transaction's entry is assigned to: a category, or another account to transfer to or from. */
sealed interface TransactionEntryTarget {
    data class Category(val categoryId: CategoryId) : TransactionEntryTarget

    data class Transfer(val accountId: AccountId) : TransactionEntryTarget
}

/** The status the input's cleared checkbox gives the transaction: cleared, or unreconciled. */
internal val TransactionInput.clearedStatus: TransactionStatusConstant
    get() = if (isCleared) TransactionStatusConstant.Cleared else TransactionStatusConstant.Unreconciled
