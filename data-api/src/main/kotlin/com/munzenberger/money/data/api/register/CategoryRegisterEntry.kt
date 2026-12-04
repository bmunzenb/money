package com.munzenberger.money.data.api.register

import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.category.CategoryId
import com.munzenberger.money.data.api.payee.PayeeId
import com.munzenberger.money.data.api.transaction.CategoryEntryId
import com.munzenberger.money.data.api.transaction.TransactionEntry
import com.munzenberger.money.data.api.transaction.TransactionId
import kotlinx.datetime.LocalDate

data class CategoryRegisterEntry(
    val transactionId: TransactionId,
    val accountId: AccountId,
    val accountName: String,
    val date: LocalDate,
    val payeeId: PayeeId?,
    val payeeName: String?,
    val categoryEntryId: CategoryEntryId,
    val categoryId: CategoryId,
    val categoryName: String,
    /** The names of the category's ancestors, from its top-level category down to its parent. */
    val ancestorCategoryNames: List<String>,
    /** The category entry's amount, from its transaction's account's view; see [TransactionEntry.amount]. */
    val amount: Money,
)
