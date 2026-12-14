package com.munzenberger.money.desktop.categories

import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.payee.PayeeId
import com.munzenberger.money.data.api.register.CategoryRegisterEntry
import com.munzenberger.money.desktop.components.columnLayoutKey
import com.munzenberger.money.desktop.components.dateColumn
import com.munzenberger.money.desktop.components.saveColumnLayout
import com.munzenberger.money.desktop.components.separatorBefore
import com.munzenberger.money.desktop.components.showAmount
import com.munzenberger.money.desktop.components.textColumn
import com.munzenberger.money.desktop.getString
import com.munzenberger.money.desktop.strings
import com.munzenberger.money.presentation.preferences.UserPreferences
import javafx.beans.property.ReadOnlyObjectWrapper
import javafx.collections.FXCollections
import javafx.collections.transformation.SortedList
import javafx.css.PseudoClass
import javafx.scene.control.ContextMenu
import javafx.scene.control.MenuItem
import javafx.scene.control.TableCell
import javafx.scene.control.TableColumn
import javafx.scene.control.TableRow
import javafx.scene.control.TableView
import javafx.scene.input.KeyCode
import javafx.scene.input.MouseButton
import kotlinx.datetime.toJavaLocalDate
import java.time.LocalDate

/**
 * A category register's table of entries, with each entry's date, account, payee, category path and amount, shown in
 * the register's order until a column is sorted. Sorting keeps applying as the entries change. Its amounts keep their
 * signs, with negative amounts in red. Entries dated after today are dimmed.
 *
 * The columns stretch to fill the table's width. They start at the same width, so they share it equally. Resizing a
 * column takes the space from the last column only, leaving the others as they are. Their order and widths are saved in
 * [preferences].
 *
 * Double-clicking an entry's row, pressing Enter while it's selected, or choosing to open its transaction from the
 * row's context menu, calls [onEntryClick] with the entry.
 * Each entry also has Go to Account, named for its account, which calls [onAccountClick] with the account's id, and
 * an entry with a payee has Go to Payee after it, named for the payee, which calls [onPayeeClick] with the payee's id.
 */
class CategoryRegisterTable(
    preferences: UserPreferences,
    private val onEntryClick: (CategoryRegisterEntry) -> Unit,
    private val onPayeeClick: (PayeeId) -> Unit,
    private val onAccountClick: (AccountId) -> Unit,
): TableView<CategoryRegisterEntry>() {

    private val dateColumn = dateColumn<CategoryRegisterEntry>(id = "date", titleKey = "register_date_column_title") {
        it.date
    }

    private val accountColumn = column(id = "account", titleKey = "category_register_account_column_title") {
        it.accountName
    }

    private val payeeColumn = column(id = "payee", titleKey = "register_payee_column_title") {
        it.payeeName.orEmpty()
    }

    // The entry's category's full path, which tells a subcategory's entries apart from the category's own.
    private val categoryColumn = column(id = "category", titleKey = "register_category_column_title") {
        categoryPathText(it.ancestorCategoryNames + it.categoryName)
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

    // The entries in the register's order. The table shows them through a sorted list bound to its sort order, so new
    // entries are sorted as they're shown.
    private val registerEntries = FXCollections.observableArrayList<CategoryRegisterEntry>()

    init {
        items = SortedList(registerEntries).apply {
            comparatorProperty().bind(this@CategoryRegisterTable.comparatorProperty())
        }
        columnResizePolicy = CONSTRAINED_RESIZE_POLICY_LAST_COLUMN
        columns.setAll(dateColumn, accountColumn, payeeColumn, categoryColumn, amountColumn)
        saveColumnLayout(preferences, COLUMN_LAYOUT_KEY)
        setRowFactory { CategoryRegisterTableRow() }
        // Opens the selected entry's transaction on Enter, as a double click does.
        setOnKeyPressed { event ->
            if (event.code == KeyCode.ENTER) {
                selectionModel.selectedItem?.let {
                    onEntryClick(it)
                    event.consume()
                }
            }
        }
    }

    /** Shows [entries], replacing the ones shown. */
    fun show(entries: List<CategoryRegisterEntry>) {
        if (entries != registerEntries) registerEntries.setAll(entries)
    }

    private fun column(id: String, titleKey: String, value: (CategoryRegisterEntry) -> String) =
        textColumn(id, titleKey, value)

    // Marks the rows of entries dated after today so the stylesheet can dim them. Today is checked as each row is
    // shown, so a row shown before midnight stays as it is until it's shown again. Gives the entries' rows a context
    // menu and calls onEntryClick on a double click.
    private inner class CategoryRegisterTableRow : TableRow<CategoryRegisterEntry>() {
        // The row reuses its menu for whichever entry it shows, so updateItem names its account and payee items for
        // the entry's account and payee. A separator comes before them.
        private val accountMenuItem = MenuItem().apply {
            setOnAction { item?.accountId?.let(onAccountClick) }
        }

        private val payeeMenuItem = MenuItem().apply {
            setOnAction { item?.payeeId?.let(onPayeeClick) }
        }

        private val entryContextMenu = ContextMenu(
            MenuItem(strings.getString("register_transaction_entry_menu_item_title")).apply {
                styleClass += "default-menu-item"
                setOnAction { item?.let(onEntryClick) }
            },
            separatorBefore(accountMenuItem, payeeMenuItem),
            accountMenuItem,
            payeeMenuItem,
        )

        // Names the payee item for the entry's payee, doubling underscores in the name so they show rather than being
        // taken as the item's mnemonic, and hides it if the entry has no payee.
        private fun showPayee(entry: CategoryRegisterEntry?) {
            val payeeName = entry?.takeIf { it.payeeId != null }?.payeeName
            payeeMenuItem.isVisible = payeeName != null
            payeeMenuItem.text = payeeName?.let {
                strings.getString("register_payee_menu_item_title", it.replace("_", "__"))
            }
        }

        // Names the account item for the entry's account, doubling underscores in the name as showPayee does.
        private fun showAccount(entry: CategoryRegisterEntry?) {
            accountMenuItem.text = entry?.let {
                strings.getString("register_account_menu_item_title", it.accountName.replace("_", "__"))
            }
        }

        init {
            setOnMouseClicked { event ->
                if (event.button == MouseButton.PRIMARY && event.clickCount == 2) {
                    item?.let(onEntryClick)
                }
            }
        }

        override fun updateItem(item: CategoryRegisterEntry?, empty: Boolean) {
            super.updateItem(item, empty)
            pseudoClassStateChanged(
                FUTURE_PSEUDO_CLASS,
                item != null && item.date.toJavaLocalDate().isAfter(LocalDate.now()),
            )
            showAccount(item)
            showPayee(item)
            contextMenu = if (empty || item == null) null else entryContextMenu
        }
    }

    private companion object {
        val FUTURE_PSEUDO_CLASS: PseudoClass = PseudoClass.getPseudoClass("future")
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
