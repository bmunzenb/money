package com.munzenberger.money.desktop.payees

import com.munzenberger.money.data.api.payee.PayeeWithLastTransactionDate
import com.munzenberger.money.desktop.components.columnLayoutKey
import com.munzenberger.money.desktop.components.dateColumn
import com.munzenberger.money.desktop.components.saveColumnLayout
import com.munzenberger.money.desktop.components.textColumn
import com.munzenberger.money.presentation.preferences.UserPreferences
import javafx.collections.FXCollections
import javafx.collections.transformation.SortedList
import javafx.scene.control.TableView

/**
 * The payee list's table, with each payee's name and the date of its most recent transaction, shown in the order
 * they're given until a column is sorted. Sorting keeps applying as the payees change.
 *
 * The columns stretch to fill the table's width. Resizing a column takes the space from the last column only, leaving
 * the others as they are. Their order and widths are saved in [preferences].
 */
class PayeeListTable(preferences: UserPreferences) : TableView<PayeeWithLastTransactionDate>() {

    private val nameColumn = textColumn<PayeeWithLastTransactionDate>(
        id = "name",
        titleKey = "payee_name_column_title",
    ) { it.payee.name }

    // Blank for a payee with no transactions.
    private val lastPaidColumn = dateColumn<PayeeWithLastTransactionDate>(
        id = "lastPaid",
        titleKey = "payee_last_paid_column_title",
    ) { it.lastTransactionDate }

    // The payees in the order they're given. The table shows them through a sorted list bound to its sort order, so
    // new payees are sorted as they're shown.
    private val payees = FXCollections.observableArrayList<PayeeWithLastTransactionDate>()

    init {
        items = SortedList(payees).apply {
            comparatorProperty().bind(this@PayeeListTable.comparatorProperty())
        }
        columnResizePolicy = CONSTRAINED_RESIZE_POLICY_LAST_COLUMN
        columns.setAll(nameColumn, lastPaidColumn)
        saveColumnLayout(preferences, COLUMN_LAYOUT_KEY)
    }

    /** Shows [payees], replacing the ones shown. */
    fun show(payees: List<PayeeWithLastTransactionDate>) {
        if (payees != this.payees) this.payees.setAll(payees)
    }

    private companion object {
        val COLUMN_LAYOUT_KEY = columnLayoutKey("payee.list.columns")
    }
}
