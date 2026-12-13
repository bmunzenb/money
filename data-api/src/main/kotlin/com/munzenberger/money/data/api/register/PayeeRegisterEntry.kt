package com.munzenberger.money.data.api.register

import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.payee.PayeeId
import com.munzenberger.money.data.api.transaction.TransactionEntry
import com.munzenberger.money.data.api.transaction.TransactionId
import kotlinx.datetime.LocalDate

data class PayeeRegisterEntry(
    val transactionId: TransactionId,
    val accountId: AccountId,
    val accountName: String,
    val date: LocalDate,
    val payeeId: PayeeId,
    val payeeName: String,
    /**
     * The transaction's amount, the sum of its entries' amounts, from its account's view; see
     * [TransactionEntry.amount].
     */
    val amount: Money,
    /** The transaction's category and transfer entries, in their order in the transaction. */
    val entries: List<RegisterTransactionEntry>,
)
