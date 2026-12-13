package com.munzenberger.money.desktop.register

import com.munzenberger.money.data.api.register.RegisterTransactionEntry
import com.munzenberger.money.desktop.categories.categoryPathText
import com.munzenberger.money.desktop.getString
import com.munzenberger.money.desktop.strings

/**
 * A transaction's category as a register shows it, from its [entries]: the category or transfer of its only entry, or
 * that it's split if it has more than one, or null if it has none.
 */
fun registerCategoryText(entries: List<RegisterTransactionEntry>): String? = when (entries.size) {
    0 -> null
    1 -> entries.single().title()
    else -> strings.getString("register_split_value")
}

/** A register's text for a transfer to the account named [accountName]. */
fun registerTransferText(accountName: String): String = strings.getString("register_transfer_value", accountName)

private fun RegisterTransactionEntry.title(): String = when (this) {
    is RegisterTransactionEntry.Category -> categoryPathText(ancestorCategoryNames + categoryName)
    is RegisterTransactionEntry.Transfer -> registerTransferText(accountName)
}
