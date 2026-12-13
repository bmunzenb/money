package com.munzenberger.money.data.api.register

import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.category.CategoryId
import com.munzenberger.money.data.api.transaction.CategoryEntryId
import com.munzenberger.money.data.api.transaction.TransferEntryId

/** One of a register's transaction's entries: a category entry, or a transfer to or from another account. */
sealed class RegisterTransactionEntry {
    abstract val amount: Money

    data class Category(
        val categoryEntryId: CategoryEntryId,
        val categoryId: CategoryId,
        val categoryName: String,
        /** The names of the category's ancestors, from its top-level category down to its parent. */
        val ancestorCategoryNames: List<String>,
        override val amount: Money,
    ) : RegisterTransactionEntry()

    data class Transfer(
        val transferEntryId: TransferEntryId,
        val accountId: AccountId,
        val accountName: String,
        override val amount: Money,
    ) : RegisterTransactionEntry()
}
