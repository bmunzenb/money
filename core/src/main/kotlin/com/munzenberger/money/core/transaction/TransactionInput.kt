package com.munzenberger.money.core.transaction

import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.category.CategoryId
import com.munzenberger.money.data.api.payee.Payee
import com.munzenberger.money.data.api.transaction.TransactionStatus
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
        /** The transfer's number. Only used for a [TransactionEntryTarget.Transfer]. */
        val transferNumber: String = "",
        /**
         * The transfer's status, or null for a new transfer, which starts unreconciled. Only used for a
         * [TransactionEntryTarget.Transfer].
         */
        val transferStatus: TransactionStatus? = null,
    )
}

/** What a transaction's entry is assigned to: a category, or another account to transfer to or from. */
sealed interface TransactionEntryTarget {
    data class Category(val categoryId: CategoryId) : TransactionEntryTarget

    data class Transfer(val accountId: AccountId) : TransactionEntryTarget
}
