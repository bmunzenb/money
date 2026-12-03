package com.munzenberger.money.desktop.transactions

import com.munzenberger.money.desktop.getString
import com.munzenberger.money.desktop.strings
import com.munzenberger.money.presentation.transactions.TransactionCategory
import com.munzenberger.money.presentation.transactions.TransactionCategoryFormatter

/** Formats a category as its full path from its top-level category, or a transfer as the account register does. */
class DefaultTransactionCategoryFormatter : TransactionCategoryFormatter {
    override fun format(category: TransactionCategory): String = when (category) {
        // The full path from the top-level category, so each category's text is distinct at any depth.
        is TransactionCategory.Category -> (category.path.ancestors + category.path.category)
            .map { it.name }
            .reduce { path, name -> strings.getString("register_subcategory_value", path, name) }
        is TransactionCategory.Transfer -> strings.getString("register_transfer_value", category.account.name)
    }
}
