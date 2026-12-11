package com.munzenberger.money.desktop.payees

import com.munzenberger.money.data.api.payee.Payee
import com.munzenberger.money.data.api.payee.PayeeWithLastTransactionDate
import com.munzenberger.money.desktop.components.columnLayoutKey
import com.munzenberger.money.desktop.components.dateColumn
import com.munzenberger.money.desktop.components.saveColumnLayout
import com.munzenberger.money.desktop.components.textColumn
import com.munzenberger.money.desktop.strings
import com.munzenberger.money.presentation.preferences.UserPreferences
import javafx.collections.FXCollections
import javafx.collections.transformation.SortedList
import javafx.scene.control.ContextMenu
import javafx.scene.control.MenuItem
import javafx.scene.control.SeparatorMenuItem
import javafx.scene.control.TableRow
import javafx.scene.control.TableView
import javafx.scene.input.KeyCode
import javafx.scene.input.MouseButton

/**
 * The payee list's table, with each payee's name and the date of its most recent transaction, shown in the order
 * they're given until a column is sorted. Sorting keeps applying as the payees change. Double-clicking a payee's row,
 * or pressing Enter with it selected, calls [onPayeeClick]; its row's context menu calls [onPayeeClick] or
 * [onPayeeSettingsClick].
 *
 * The columns stretch to fill the table's width. Resizing a column takes the space from the last column only, leaving
 * the others as they are. Their order and widths are saved in [preferences].
 */
class PayeeListTable(
    preferences: UserPreferences,
    private val onPayeeClick: (Payee) -> Unit,
    private val onPayeeSettingsClick: (Payee) -> Unit,
) : TableView<PayeeWithLastTransactionDate>() {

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
        setRowFactory { PayeeListTableRow() }
        // Opens the selected payee on Enter, as a double click does.
        setOnKeyPressed { event ->
            if (event.code == KeyCode.ENTER) {
                selectionModel.selectedItem?.let {
                    onPayeeClick(it.payee)
                    event.consume()
                }
            }
        }
        columns.setAll(nameColumn, lastPaidColumn)
        saveColumnLayout(preferences, COLUMN_LAYOUT_KEY)
    }

    /** Shows [payees], replacing the ones shown. */
    fun show(payees: List<PayeeWithLastTransactionDate>) {
        if (payees != this.payees) this.payees.setAll(payees)
    }

    // Gives each payee's row a context menu, and opens its payee on a double click.
    private inner class PayeeListTableRow : TableRow<PayeeWithLastTransactionDate>() {
        // Opens or edits the payee in the row. The row reuses it for whichever payee it shows.
        private val payeeContextMenu = ContextMenu(
            MenuItem(strings.getString("payee_register_menu_item_title")).apply {
                styleClass += "default-menu-item"
                setOnAction { item?.let { onPayeeClick(it.payee) } }
            },
            SeparatorMenuItem(),
            MenuItem(strings.getString("payee_settings_menu_item_title")).apply {
                setOnAction { item?.let { onPayeeSettingsClick(it.payee) } }
            },
        )

        init {
            setOnMouseClicked { event ->
                if (event.button == MouseButton.PRIMARY && event.clickCount == 2) {
                    item?.let { onPayeeClick(it.payee) }
                }
            }
        }

        override fun updateItem(item: PayeeWithLastTransactionDate?, empty: Boolean) {
            super.updateItem(item, empty)
            contextMenu = if (empty || item == null) null else payeeContextMenu
        }
    }

    private companion object {
        val COLUMN_LAYOUT_KEY = columnLayoutKey("payee.list.columns")
    }
}
