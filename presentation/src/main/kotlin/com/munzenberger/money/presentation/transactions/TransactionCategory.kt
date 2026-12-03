package com.munzenberger.money.presentation.transactions

import com.munzenberger.money.core.category.CategoryPath
import com.munzenberger.money.data.api.account.Account

/** What a transaction's entry can be assigned to: a category, or another account to transfer to or from. */
sealed interface TransactionCategory {
    data class Category(val path: CategoryPath) : TransactionCategory

    data class Transfer(val account: Account) : TransactionCategory
}
