package com.munzenberger.money.desktop.register

import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.category.CategoryId
import com.munzenberger.money.data.api.payee.PayeeId
import com.munzenberger.money.data.api.register.AccountRegisterEntry
import com.munzenberger.money.data.api.register.RegisterTransactionEntry
import com.munzenberger.money.data.api.transaction.TransactionId
import com.munzenberger.money.data.api.transaction.TransactionStatusConstant
import com.munzenberger.money.desktop.components.columnLayoutKey
import com.munzenberger.money.desktop.components.dateColumn
import com.munzenberger.money.desktop.components.saveColumnLayout
import com.munzenberger.money.desktop.components.separatorBefore
import com.munzenberger.money.desktop.components.textColumn
import com.munzenberger.money.desktop.getString
import com.munzenberger.money.desktop.strings
import com.munzenberger.money.presentation.preferences.UserPreferences
import com.munzenberger.money.presentation.register.RegisterAmountColumns
import com.munzenberger.money.presentation.register.decrease
import com.munzenberger.money.presentation.register.increase
import com.munzenberger.money.presentation.register.registerBalance
import javafx.beans.property.ReadOnlyObjectWrapper
import javafx.collections.FXCollections
import javafx.collections.transformation.SortedList
import javafx.css.PseudoClass
import javafx.scene.control.ContextMenu
import javafx.scene.control.MenuItem
import javafx.scene.control.SeparatorMenuItem
import javafx.scene.control.TableColumn
import javafx.scene.control.TableRow
import javafx.scene.control.TableView
import javafx.scene.input.KeyCode
import javafx.scene.input.MouseButton
import kotlinx.datetime.toJavaLocalDate
import java.time.LocalDate

/**
 * An account register's table of entries, shown in the register's order until a column is sorted. Sorting keeps
 * applying as the entries change. Each entry's balance is still the account's balance after it in the register's
 * order, so it doesn't follow from the rows above it when the table is sorted by another column. Entries dated after
 * today are dimmed.
 *
 * Each entry's amount shows as a positive value in one of two columns, for amounts that lower the account's balance
 * and amounts that raise it, named for the kind of account (e.g. Payment and Deposit, or Charge and Payment). Only the
 * balance column shows signs, with a negative balance in red. A liability's balances show as the amount owed, so a debt
 * is positive and only an overpayment is red.
 *
 * The columns stretch to fill the table's width. They start at the same width, so they share it equally. Resizing a
 * column takes the space from the last column only, leaving the others as they are. Their order and widths are saved in
 * [preferences].
 *
 * Double-clicking an entry's row, pressing Enter while it's selected, or choosing Open Details from its context menu,
 * calls [onEntryClick] with the entry.
 * A transaction's context menu also has Delete Transaction, which, like pressing Delete while it's selected, calls
 * [onDeleteTransactionClick] with its id to ask the user to confirm deleting it; a transfer's doesn't, since it's an
 * entry of another account's transaction. A transfer's context menu instead has Open Transaction Details, which calls
 * [onTransferTransactionClick] with the id of that transaction.
 * A transfer, or a transaction whose only entry is a transfer, also has Go to Account, named for the account the
 * transfer is with, which calls [onAccountClick] with the account's id. A transaction whose only entry is a category
 * entry instead has Go to Category, named for the category's path, which calls [onCategoryClick] with the category's
 * id; a split transaction or a transfer has neither. An entry with a payee also has Go to Payee, after those, named for
 * the payee, which calls [onPayeeClick] with the payee's id.
 */
class AccountRegisterTable(
    preferences: UserPreferences,
    private val onEntryClick: (AccountRegisterEntry) -> Unit,
    private val onDeleteTransactionClick: (TransactionId) -> Unit,
    private val onTransferTransactionClick: (TransactionId) -> Unit,
    private val onPayeeClick: (PayeeId) -> Unit,
    private val onAccountClick: (AccountId) -> Unit,
    private val onCategoryClick: (CategoryId) -> Unit,
): TableView<AccountRegisterEntry>() {

    private val numberColumn = column(id = "number", titleKey = "register_number_column_title") {
        it.number.orEmpty()
    }

    private val dateColumn = dateColumn<AccountRegisterEntry>(id = "date", titleKey = "register_date_column_title") {
        it.date
    }

    private val payeeColumn = column(id = "payee", titleKey = "register_payee_column_title") {
        it.payeeName.orEmpty()
    }

    private val categoryColumn = column(id = "category", titleKey = "register_category_column_title") {
        it.category().orEmpty()
    }

    private val statusColumn = column(id = "status", titleKey = "register_status_column_title") {
        when (it.status.value) {
            TransactionStatusConstant.Unreconciled -> ""
            TransactionStatusConstant.Cleared -> strings.getString("register_status_cleared")
            TransactionStatusConstant.Reconciled -> strings.getString("register_status_reconciled")
        }
    }.apply {
        styleClass += "status-column"
    }

    // Each entry's amount shows, as a positive value, in the column for whether it lowers or raises the balance. Their
    // titles depend on the kind of account, so show sets them.
    private val decreaseColumn = amountColumn(id = DECREASE_COLUMN_ID) { it.decrease }

    private val increaseColumn = amountColumn(id = INCREASE_COLUMN_ID) { it.increase }

    // Whether the balances show as the amount owed, which show sets once the account loads.
    private var balanceOwed = false

    private val balanceColumn = amountColumn(id = "balance", strings.getString("balance_column_title")) {
        it.balance.registerBalance(balanceOwed)
    }

    // The entries in the register's order. The table shows them through a sorted list bound to its sort order, so new
    // entries are sorted as they're shown.
    private val registerEntries = FXCollections.observableArrayList<AccountRegisterEntry>()

    init {
        items = SortedList(registerEntries).apply {
            comparatorProperty().bind(this@AccountRegisterTable.comparatorProperty())
        }
        columnResizePolicy = CONSTRAINED_RESIZE_POLICY_LAST_COLUMN
        columns.setAll(
            numberColumn,
            dateColumn,
            payeeColumn,
            categoryColumn,
            statusColumn,
            decreaseColumn,
            increaseColumn,
            balanceColumn,
        )
        saveColumnLayout(preferences, COLUMN_LAYOUT_KEY)
        setRowFactory { AccountRegisterTableRow() }
        // Opens the selected entry's details on Enter, as a double click does, and asks to delete the selected
        // transaction on Delete, as its context menu does. A transfer can't be deleted from here, so Delete ignores it.
        setOnKeyPressed { event ->
            when (event.code) {
                KeyCode.ENTER -> selectionModel.selectedItem?.let {
                    onEntryClick(it)
                    event.consume()
                }
                KeyCode.DELETE -> (selectionModel.selectedItem as? AccountRegisterEntry.Transaction)?.let {
                    onDeleteTransactionClick(it.transactionId)
                    event.consume()
                }
                else -> {}
            }
        }
    }

    /**
     * Shows [entries], replacing the ones shown, with amount columns named for [amountColumns], and balances as the
     * amount owed if [balanceOwed] is true. A null [amountColumns] or [balanceOwed] keeps what's shown.
     */
    fun show(entries: List<AccountRegisterEntry>, amountColumns: RegisterAmountColumns?, balanceOwed: Boolean?) {
        val balanceOwedChanged = balanceOwed != null && balanceOwed != this.balanceOwed
        balanceOwed?.let { this.balanceOwed = it }
        if (entries != registerEntries) {
            registerEntries.setAll(entries)
        } else if (balanceOwedChanged) {
            // The entries are the same, such as when the account's type changes, so their balances need showing again.
            refresh()
        }
        amountColumns?.let { showAmountColumnTitles(it) }
    }

    private fun showAmountColumnTitles(amountColumns: RegisterAmountColumns) {
        decreaseColumn.text = amountColumns.decreaseTitle
        increaseColumn.text = amountColumns.increaseTitle
    }

    private fun column(id: String, titleKey: String, value: (AccountRegisterEntry) -> String) =
        textColumn(id, titleKey, value)

    // A right-aligned column of amounts, with negative amounts in red. Only the balance column has any, since the
    // others show their amounts as positive values.
    private fun amountColumn(id: String, title: String = "", value: (AccountRegisterEntry) -> Money?) =
        TableColumn<AccountRegisterEntry, Money?>(title).apply {
            this.id = id
            styleClass += "amount-column"
            setCellValueFactory { features -> ReadOnlyObjectWrapper(features.value?.let(value)) }
            setCellFactory { RegisterAmountCell() }
        }

    // Marks the rows of entries dated after today so the stylesheet can dim them. Today is checked as each row is
    // shown, so a row shown before midnight stays as it is until it's shown again. Gives the entries' rows a context
    // menu and shows their entry's details on a double click.
    private inner class AccountRegisterTableRow : TableRow<AccountRegisterEntry>() {
        // The row reuses its menus for whichever entry it shows: a transfer's shows its details or those of the
        // transaction it belongs to, and a transaction's can also delete it. Both go to the account the entry
        // transfers with if it's a transfer or a transaction whose only entry is a transfer, and to the entry's payee
        // if it has one, so each has its own account and payee items, which updateItem names for the entry's account
        // and payee. A transaction's can also go to the category of its only entry if that's a category entry, through
        // a category item updateItem names for it. A separator comes before these items, and shows only while one of
        // them does.
        private val transferAccountMenuItem = accountMenuItem()

        private val transferPayeeMenuItem = payeeMenuItem()

        private val transactionAccountMenuItem = accountMenuItem()

        private val transactionCategoryMenuItem = MenuItem().apply {
            setOnAction {
                (item as? AccountRegisterEntry.Transaction)
                    ?.let { singleCategoryEntry(it.entries) }
                    ?.let { onCategoryClick(it.categoryId) }
            }
        }

        private val transactionPayeeMenuItem = payeeMenuItem()

        private val transferContextMenu = ContextMenu(
            detailsMenuItem(strings.getString("register_transfer_entry_menu_item_title")),
            MenuItem(strings.getString("register_transfer_transaction_menu_item_title")).apply {
                setOnAction {
                    (item as? AccountRegisterEntry.Transfer)?.let { onTransferTransactionClick(it.transactionId) }
                }
            },
            separatorBefore(transferAccountMenuItem, transferPayeeMenuItem),
            transferAccountMenuItem,
            transferPayeeMenuItem,
        )

        private val transactionContextMenu = ContextMenu(
            detailsMenuItem(strings.getString("register_transaction_entry_menu_item_title")),
            separatorBefore(transactionAccountMenuItem, transactionCategoryMenuItem, transactionPayeeMenuItem),
            transactionAccountMenuItem,
            transactionCategoryMenuItem,
            transactionPayeeMenuItem,
            SeparatorMenuItem(),
            MenuItem(strings.getString("register_delete_transaction_menu_item_title")).apply {
                setOnAction {
                    (item as? AccountRegisterEntry.Transaction)?.let { onDeleteTransactionClick(it.transactionId) }
                }
            },
        )

        private fun detailsMenuItem(text: String) = MenuItem(text).apply {
            styleClass += "default-menu-item"
            setOnAction { item?.let(onEntryClick) }
        }

        private fun accountMenuItem() = MenuItem().apply {
            setOnAction { item?.transferAccountId()?.let(onAccountClick) }
        }

        private fun payeeMenuItem() = MenuItem().apply {
            setOnAction { item?.payeeId?.let(onPayeeClick) }
        }

        // Names the payee item for the entry's payee, doubling underscores in the name so they show rather than being
        // taken as the item's mnemonic, and hides it if the entry has no payee.
        private fun MenuItem.showPayee(entry: AccountRegisterEntry?) {
            val payeeName = entry?.takeIf { it.payeeId != null }?.payeeName
            isVisible = payeeName != null
            text = payeeName?.let { strings.getString("register_payee_menu_item_title", it.replace("_", "__")) }
        }

        // Names the account item for the account the entry transfers with, doubling underscores in the name as
        // showPayee does, and hides it unless the entry is a transfer or a transaction whose only entry is a transfer.
        private fun MenuItem.showTransferAccount(entry: AccountRegisterEntry?) {
            val accountName = entry?.transferAccountName()
            isVisible = accountName != null
            text = accountName?.let { strings.getString("register_account_menu_item_title", it.replace("_", "__")) }
        }

        // Names the category item for the category of the entry's only entry, and hides it unless the entry is a
        // transaction whose only entry is a category entry.
        private fun MenuItem.showCategory(entry: AccountRegisterEntry?) {
            val categoryEntry = (entry as? AccountRegisterEntry.Transaction)?.let { singleCategoryEntry(it.entries) }
            isVisible = categoryEntry != null
            text = categoryEntry?.let(::categoryMenuItemText)
        }

        init {
            setOnMouseClicked { event ->
                if (event.button == MouseButton.PRIMARY && event.clickCount == 2) {
                    item?.let(onEntryClick)
                }
            }
        }

        override fun updateItem(item: AccountRegisterEntry?, empty: Boolean) {
            super.updateItem(item, empty)
            pseudoClassStateChanged(
                FUTURE_PSEUDO_CLASS,
                item != null && item.date.toJavaLocalDate().isAfter(LocalDate.now()),
            )
            transferAccountMenuItem.showTransferAccount(item)
            transferPayeeMenuItem.showPayee(item)
            transactionAccountMenuItem.showTransferAccount(item)
            transactionCategoryMenuItem.showCategory(item)
            transactionPayeeMenuItem.showPayee(item)
            contextMenu = when {
                empty -> null
                item is AccountRegisterEntry.Transaction -> transactionContextMenu
                item is AccountRegisterEntry.Transfer -> transferContextMenu
                else -> null
            }
        }
    }

    private companion object {
        val FUTURE_PSEUDO_CLASS: PseudoClass = PseudoClass.getPseudoClass("future")
        val COLUMN_LAYOUT_KEY = columnLayoutKey("account.register.columns")
        const val DECREASE_COLUMN_ID = "decrease"
        const val INCREASE_COLUMN_ID = "increase"
    }
}

/** The transaction's only entry if it's a transfer, or null if it has other entries or its only one is a category's. */
private fun AccountRegisterEntry.Transaction.transferEntry(): RegisterTransactionEntry.Transfer? =
    entries.singleOrNull() as? RegisterTransactionEntry.Transfer

/**
 * The id of the account the entry transfers with: a transfer's transaction's account, or the account of a transaction's
 * only entry if it's a transfer. Null for a transaction with category entries or more than one entry.
 */
private fun AccountRegisterEntry.transferAccountId(): AccountId? = when (this) {
    is AccountRegisterEntry.Transaction -> transferEntry()?.accountId
    is AccountRegisterEntry.Transfer -> accountId
}

/** The name of the account the entry transfers with, as for [transferAccountId]. */
private fun AccountRegisterEntry.transferAccountName(): String? = when (this) {
    is AccountRegisterEntry.Transaction -> transferEntry()?.accountName
    is AccountRegisterEntry.Transfer -> accountName
}

/** The entry's category, or the account it transfers to, or null if it has neither. */
private fun AccountRegisterEntry.category(): String? = when (this) {
    is AccountRegisterEntry.Transaction -> registerCategoryText(entries)
    is AccountRegisterEntry.Transfer -> registerTransferText(accountName)
}
