package com.munzenberger.money.desktop.register

import com.munzenberger.money.data.api.register.RegisterTransactionEntry
import com.munzenberger.money.desktop.categories.categoryPathText
import com.munzenberger.money.desktop.getString
import com.munzenberger.money.desktop.strings

/**
 * The category column's text for a transaction with [entries]: its only entry's category path, or the account it
 * transfers to, or that it's split if it has several entries, or null if it has none.
 */
fun registerCategoryText(entries: List<RegisterTransactionEntry>): String? = when (entries.size) {
    0 -> null
    1 -> entries.single().title()
    else -> strings.getString("register_split_value")
}

private fun RegisterTransactionEntry.title(): String = when (this) {
    is RegisterTransactionEntry.Category -> categoryPathText(ancestorCategoryNames + categoryName)
    is RegisterTransactionEntry.Transfer -> strings.getString("register_transfer_value", accountName)
}
