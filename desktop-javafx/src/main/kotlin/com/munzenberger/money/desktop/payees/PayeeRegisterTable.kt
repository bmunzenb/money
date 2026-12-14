package com.munzenberger.money.desktop.payees

import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.category.CategoryId
import com.munzenberger.money.data.api.register.PayeeRegisterEntry
import com.munzenberger.money.desktop.components.columnLayoutKey
import com.munzenberger.money.desktop.components.dateColumn
import com.munzenberger.money.desktop.components.saveColumnLayout
import com.munzenberger.money.desktop.components.showAmount
import com.munzenberger.money.desktop.components.textColumn
import com.munzenberger.money.desktop.getString
import com.munzenberger.money.desktop.register.categoryMenuItemText
import com.munzenberger.money.desktop.register.registerCategoryText
import com.munzenberger.money.desktop.register.singleCategoryEntry
import com.munzenberger.money.desktop.strings
import com.munzenberger.money.presentation.preferences.UserPreferences
import javafx.beans.property.ReadOnlyObjectWrapper
import javafx.collections.FXCollections
import javafx.collections.transformation.SortedList
import javafx.css.PseudoClass
import javafx.scene.control.ContextMenu
import javafx.scene.control.MenuItem
import javafx.scene.control.SeparatorMenuItem
import javafx.scene.control.TableCell
import javafx.scene.control.TableColumn
import javafx.scene.control.TableRow
import javafx.scene.control.TableView
import javafx.scene.input.KeyCode
import javafx.scene.input.MouseButton
import kotlinx.datetime.toJavaLocalDate
import java.time.LocalDate

/**
 * A payee register's table of entries, with each entry's date, account, category and amount, shown in the register's
 * order until a column is sorted. Sorting keeps applying as the entries change. Each entry's category shows as the
 * account register shows a transaction's (see [registerCategoryText]). Its amounts keep their signs, with negative
 * amounts in red. Entries dated after today are dimmed.
 *
 * The columns stretch to fill the table's width. They start at the same width, so they share it equally. Resizing a
 * column takes the space from the last column only, leaving the others as they are. Their order and widths are saved in
 * [preferences].
 *
 * Double-clicking an entry's row, pressing Enter while it's selected, or choosing to open its transaction from the
 * row's context menu, calls [onEntryClick] with the entry.
 * Each entry also has Go to Account, named for its account, which calls [onAccountClick] with the account's id. An
 * entry whose transaction has a single category entry also has Go to Category, after it, named for the category's
 * path, which calls [onCategoryClick] with the category's id; a split transaction or a transfer doesn't.
 */
class PayeeRegisterTable(
    preferences: UserPreferences,
    private val onEntryClick: (PayeeRegisterEntry) -> Unit,
    private val onAccountClick: (AccountId) -> Unit,
    private val onCategoryClick: (CategoryId) -> Unit,
) : TableView<PayeeRegisterEntry>() {

    private val dateColumn = dateColumn<PayeeRegisterEntry>(id = "date", titleKey = "register_date_column_title") {
        it.date
    }

    private val accountColumn = textColumn<PayeeRegisterEntry>(
        id = "account",
        titleKey = "payee_register_account_column_title",
    ) {
        it.accountName
    }

    private val categoryColumn = textColumn<PayeeRegisterEntry>(
        id = "category",
        titleKey = "register_category_column_title",
    ) {
        registerCategoryText(it.entries).orEmpty()
    }

    // A right-aligned column of amounts, with negative amounts in red.
    private val amountColumn = TableColumn<PayeeRegisterEntry, Money?>(
        strings.getString("payee_register_amount_column_title"),
    ).apply {
        id = "amount"
        styleClass += "amount-column"
        setCellValueFactory { features -> ReadOnlyObjectWrapper(features.value?.amount) }
        setCellFactory { PayeeRegisterAmountCell() }
    }

    // The entries in the register's order. The table shows them through a sorted list bound to its sort order, so new
    // entries are sorted as they're shown.
    private val registerEntries = FXCollections.observableArrayList<PayeeRegisterEntry>()

    init {
        items = SortedList(registerEntries).apply {
            comparatorProperty().bind(this@PayeeRegisterTable.comparatorProperty())
        }
        columnResizePolicy = CONSTRAINED_RESIZE_POLICY_LAST_COLUMN
        columns.setAll(dateColumn, accountColumn, categoryColumn, amountColumn)
        saveColumnLayout(preferences, COLUMN_LAYOUT_KEY)
        setRowFactory { PayeeRegisterTableRow() }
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
    fun show(entries: List<PayeeRegisterEntry>) {
        if (entries != registerEntries) registerEntries.setAll(entries)
    }

    // Marks the rows of entries dated after today so the stylesheet can dim them. Today is checked as each row is
    // shown, so a row shown before midnight stays as it is until it's shown again. Gives the entries' rows a context
    // menu and calls onEntryClick on a double click.
    private inner class PayeeRegisterTableRow : TableRow<PayeeRegisterEntry>() {
        // The row reuses its menu for whichever entry it shows, so updateItem names its account and category items for
        // the entry's account and category.
        private val accountMenuItem = MenuItem().apply {
            setOnAction { item?.accountId?.let(onAccountClick) }
        }

        private val categoryMenuItem = MenuItem().apply {
            setOnAction { item?.let { singleCategoryEntry(it.entries) }?.let { onCategoryClick(it.categoryId) } }
        }

        private val entryContextMenu = ContextMenu(
            MenuItem(strings.getString("register_transaction_entry_menu_item_title")).apply {
                styleClass += "default-menu-item"
                setOnAction { item?.let(onEntryClick) }
            },
            SeparatorMenuItem(),
            accountMenuItem,
            categoryMenuItem,
        )

        // Names the account item for the entry's account, doubling underscores in the name so they show rather than
        // being taken as the item's mnemonic.
        private fun showAccount(entry: PayeeRegisterEntry?) {
            accountMenuItem.text = entry?.let {
                strings.getString("register_account_menu_item_title", it.accountName.replace("_", "__"))
            }
        }

        // Names the category item for the category of the entry's only entry, and hides it unless that's a category
        // entry.
        private fun showCategory(entry: PayeeRegisterEntry?) {
            val categoryEntry = entry?.let { singleCategoryEntry(it.entries) }
            categoryMenuItem.isVisible = categoryEntry != null
            categoryMenuItem.text = categoryEntry?.let(::categoryMenuItemText)
        }

        init {
            setOnMouseClicked { event ->
                if (event.button == MouseButton.PRIMARY && event.clickCount == 2) {
                    item?.let(onEntryClick)
                }
            }
        }

        override fun updateItem(item: PayeeRegisterEntry?, empty: Boolean) {
            super.updateItem(item, empty)
            pseudoClassStateChanged(
                FUTURE_PSEUDO_CLASS,
                item != null && item.date.toJavaLocalDate().isAfter(LocalDate.now()),
            )
            showAccount(item)
            showCategory(item)
            contextMenu = if (empty || item == null) null else entryContextMenu
        }
    }

    private companion object {
        val FUTURE_PSEUDO_CLASS: PseudoClass = PseudoClass.getPseudoClass("future")
        val COLUMN_LAYOUT_KEY = columnLayoutKey("payee.register.columns")
    }
}

/**
 * Shows an entry's amount in the accounting format without a currency symbol. A negative amount is marked so the
 * stylesheet shows it in red.
 */
private class PayeeRegisterAmountCell : TableCell<PayeeRegisterEntry, Money?>() {
    override fun updateItem(item: Money?, empty: Boolean) {
        super.updateItem(item, empty)
        showAmount(item, asCurrency = false)
    }
}
