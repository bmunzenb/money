package com.munzenberger.money.desktop.categories

import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.register.CategoryRegisterEntry
import com.munzenberger.money.desktop.components.columnLayoutKey
import com.munzenberger.money.desktop.components.dateColumn
import com.munzenberger.money.desktop.components.saveColumnLayout
import com.munzenberger.money.desktop.components.showAmount
import com.munzenberger.money.desktop.components.textColumn
import com.munzenberger.money.desktop.strings
import com.munzenberger.money.presentation.preferences.UserPreferences
import javafx.beans.property.ReadOnlyObjectWrapper
import javafx.scene.control.TableCell
import javafx.scene.control.TableColumn
import javafx.scene.control.TableView

/**
 * A category register's table of entries, with each entry's date, account, payee and amount. Its amounts keep their
 * signs, with negative amounts in red.
 *
 * The columns stretch to fill the table's width. They start at the same width, so they share it equally. Resizing a
 * column takes the space from the last column only, leaving the others as they are. Their order and widths are saved in
 * [preferences].
 */
class CategoryRegisterTable(
    preferences: UserPreferences,
) : TableView<CategoryRegisterEntry>() {

    private val dateColumn = dateColumn<CategoryRegisterEntry>(id = "date", titleKey = "register_date_column_title") {
        it.date
    }

    private val accountColumn = column(id = "account", titleKey = "category_register_account_column_title") {
        it.accountName
    }

    private val payeeColumn = column(id = "payee", titleKey = "register_payee_column_title") {
        it.payeeName.orEmpty()
    }

    // A right-aligned column of amounts, with negative amounts in red.
    private val amountColumn = TableColumn<CategoryRegisterEntry, Money?>(
        strings.getString("category_register_amount_column_title"),
    ).apply {
        id = "amount"
        styleClass += "amount-column"
        setCellValueFactory { features -> ReadOnlyObjectWrapper(features.value?.amount) }
        setCellFactory { CategoryRegisterAmountCell() }
    }

    init {
        columnResizePolicy = CONSTRAINED_RESIZE_POLICY_LAST_COLUMN
        columns.setAll(dateColumn, accountColumn, payeeColumn, amountColumn)
        saveColumnLayout(preferences, COLUMN_LAYOUT_KEY)
    }

    private fun column(id: String, titleKey: String, value: (CategoryRegisterEntry) -> String) =
        textColumn(id, titleKey, value)

    private companion object {
        val COLUMN_LAYOUT_KEY = columnLayoutKey("category.register.columns")
    }
}

/**
 * Shows an entry's amount in the accounting format without a currency symbol. A negative amount is marked so the
 * stylesheet shows it in red.
 */
private class CategoryRegisterAmountCell : TableCell<CategoryRegisterEntry, Money?>() {
    override fun updateItem(item: Money?, empty: Boolean) {
        super.updateItem(item, empty)
        showAmount(item, asCurrency = false)
    }
}
