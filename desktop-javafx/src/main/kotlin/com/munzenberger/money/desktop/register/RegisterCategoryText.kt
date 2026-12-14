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

/**
 * The transaction's only entry, from its [entries], if it's a category entry, or null if it has none, more than one
 * (a split) or its only one is a transfer.
 */
fun singleCategoryEntry(entries: List<RegisterTransactionEntry>): RegisterTransactionEntry.Category? =
    entries.singleOrNull() as? RegisterTransactionEntry.Category

/**
 * The text of a Go to Category menu item for [entry]'s category, named for its full path, doubling underscores so they
 * show rather than being taken as the item's mnemonic.
 */
fun categoryMenuItemText(entry: RegisterTransactionEntry.Category): String = strings.getString(
    "register_category_menu_item_title",
    categoryPathText(entry.ancestorCategoryNames + entry.categoryName).replace("_", "__"),
)

/** A register's text for a transfer to the account named [accountName]. */
fun registerTransferText(accountName: String): String = strings.getString("register_transfer_value", accountName)

private fun RegisterTransactionEntry.title(): String = when (this) {
    is RegisterTransactionEntry.Category -> categoryPathText(ancestorCategoryNames + categoryName)
    is RegisterTransactionEntry.Transfer -> registerTransferText(accountName)
}
