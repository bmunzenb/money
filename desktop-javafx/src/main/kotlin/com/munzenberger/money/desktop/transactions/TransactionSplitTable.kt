package com.munzenberger.money.desktop.transactions

import com.munzenberger.money.desktop.components.FilterComboBox
import com.munzenberger.money.desktop.components.column
import com.munzenberger.money.presentation.transactions.TransactionEntryInput
import javafx.beans.property.ObjectProperty
import javafx.beans.property.ReadOnlyObjectProperty
import javafx.beans.property.ReadOnlyObjectWrapper
import javafx.beans.property.SimpleObjectProperty
import javafx.beans.value.ChangeListener
import javafx.collections.FXCollections
import javafx.collections.ObservableList
import javafx.event.EventHandler
import javafx.geometry.Pos
import javafx.scene.Node
import javafx.scene.control.SelectionMode
import javafx.scene.control.TableColumn
import javafx.scene.control.TableView
import javafx.scene.control.TextField
import javafx.scene.input.KeyCode
import javafx.scene.input.KeyEvent
import javafx.scene.input.MouseEvent
import kotlin.uuid.Uuid

/**
 * The split dialog's table of the transaction's entries, one row per entry in the form's order, showing each entry's
 * category, memo and amount as the user has entered them.
 *
 * Clicking a row that's already selected, or double-clicking any row, edits that row, with the focus in the field of
 * the cell clicked. Pressing Enter or F2 while the table has the focus edits the selected row, with the focus in its
 * category's field. Pressing Delete while the table has the focus removes the selected row, passing its key to
 * [onRemove], as the Remove button does. A row's category is edited in a combo box, as in the transaction form, and
 * each change to its text is passed to [onCategoryChange] with the entry's key. Its memo is edited in a text field,
 * and each change to it is passed to [onMemoChange]. Its amount is edited in a text field, as in the transaction form:
 * each change to its text is passed to [onAmountChange], and leaving it to [onAmountFocusLost]. Pressing Enter, or the
 * focus or a mouse press leaving the row, stops editing it, keeping its changes. Pressing Escape cancels editing it,
 * passing its category, memo and amount as they were when editing started back to the same handlers.
 *
 * Each row holds its entry in a property, so a change to an entry, such as the user typing in one of its fields,
 * updates the row's cells in place. Replacing a row in the table's items would instead have the table rebuild all its
 * cells, taking the focus from the field being typed in.
 *
 * The columns stretch to fill the table's width. Resizing a column takes the space from the last column only, leaving
 * the others as they are.
 */
internal class TransactionSplitTable(
    private val onCategoryChange: (key: Uuid, categoryText: String) -> Unit,
    private val onMemoChange: (key: Uuid, memo: String) -> Unit,
    private val onAmountChange: (key: Uuid, amountText: String) -> Unit,
    private val onAmountFocusLost: (key: Uuid) -> Unit,
    private val onRemove: (key: Uuid) -> Unit,
) : TableView<TransactionSplitRow>() {

    /** The row being edited, and the column whose field takes the focus as editing starts; null while none is. */
    data class EditingRow(val key: Uuid, val column: TableColumn<*, *>?)

    private val editingRowWrapper = ReadOnlyObjectWrapper<EditingRow?>(null)
    val editingRow: ReadOnlyObjectProperty<EditingRow?> = editingRowWrapper.readOnlyProperty

    // The editing row's entry as it was when editing started, which cancelling puts back; null while none is edited.
    private var entryBeforeEditing: TransactionEntryInput? = null

    // Followed by the rows' combo boxes, so they all list the same categories.
    private val categoryTexts: ObservableList<String> = FXCollections.observableArrayList()

    // Picks a category or transfer account from the list, filtered by the typed text, or takes a new category's typed
    // name, as the form's does. A row whose category couldn't be saved is shown as an error.
    private val categoryColumn = entryColumn(id = "category", titleKey = "split_category_column_title").apply {
        setCellFactory {
            val comboBox = FilterComboBox().apply { followItems(categoryTexts) }
            TransactionSplitFieldCell(
                table = this@TransactionSplitTable,
                field = comboBox,
                editor = comboBox.editor,
                textOf = { it.categoryText },
                onTextChange = onCategoryChange,
                isError = { it.categoryError != null },
            )
        }
    }

    private val memoColumn = entryColumn(id = "memo", titleKey = "split_memo_column_title").apply {
        setCellFactory {
            val textField = TextField()
            TransactionSplitFieldCell(
                table = this@TransactionSplitTable,
                field = textField,
                editor = textField,
                textOf = { it.memo },
                onTextChange = onMemoChange,
            )
        }
    }

    // The amount's text as entered, right-aligned like the other tables' amounts. Leaving its field checks the amount,
    // as the form's amount field does, and an amount that isn't valid is shown as an error.
    private val amountColumn = entryColumn(id = "amount", titleKey = "split_amount_column_title").apply {
        styleClass += "amount-column"
        setCellFactory {
            val textField = TextField().apply { alignment = Pos.CENTER_RIGHT }
            TransactionSplitFieldCell(
                table = this@TransactionSplitTable,
                field = textField,
                editor = textField,
                textOf = { it.amountText },
                onTextChange = onAmountChange,
                onFocusLost = onAmountFocusLost,
                isError = { it.isAmountError },
            )
        }
    }

    // Stop editing once the focus, or a mouse press, goes anywhere outside the editing row.
    private val focusOwnerListener = ChangeListener<Node?> { _, _, owner ->
        if (owner == null || !isInEditingRow(owner)) stopEditing()
    }

    private val mousePressedFilter = EventHandler<MouseEvent> { event ->
        if (!isInEditingRow(event.target as? Node)) stopEditing()
    }

    init {
        columnResizePolicy = CONSTRAINED_RESIZE_POLICY_LAST_COLUMN
        columns.setAll(categoryColumn, memoColumn, amountColumn)
        // The rows follow the form's order, so they aren't sortable.
        columns.forEach { it.isSortable = false }
        // The buttons beside the table and editing act on one row, and the selection follows that row by key, so only
        // one row can be selected. It's the default, but set here since the table relies on it.
        selectionModel.selectionMode = SelectionMode.SINGLE

        // Enter or F2 on the table itself, rather than in a row's field, edits the selected row, as the Edit button
        // does. It's taken here, so Enter doesn't also press the dialog's default button. With no row selected, Enter
        // goes on to the default button.
        addEventFilter(KeyEvent.KEY_PRESSED) { event ->
            val isEditKey = event.code == KeyCode.ENTER || event.code == KeyCode.F2
            val canEdit = editingRow.value == null && selectionModel.selectedItem != null
            if (isEditKey && event.target === this && canEdit) {
                editSelectedRow()
                event.consume()
            }
        }

        // Delete on the table itself, rather than in a row's field where it edits the text, removes the selected row,
        // as the Remove button does.
        addEventFilter(KeyEvent.KEY_PRESSED) { event ->
            val selectedKey = selectionModel.selectedItem?.key?.takeIf { editingRow.value == null }
            if (event.code == KeyCode.DELETE && event.target === this && selectedKey != null) {
                onRemove(selectedKey)
                event.consume()
            }
        }

        sceneProperty().addListener { _, oldScene, newScene ->
            oldScene?.focusOwnerProperty()?.removeListener(focusOwnerListener)
            oldScene?.removeEventFilter(MouseEvent.MOUSE_PRESSED, mousePressedFilter)
            newScene?.focusOwnerProperty()?.addListener(focusOwnerListener)
            newScene?.addEventFilter(MouseEvent.MOUSE_PRESSED, mousePressedFilter)
        }
    }

    /**
     * Edits the row with [key], putting the focus in [column]'s field. Its entry is remembered as it is, so cancelling
     * puts it back.
     */
    fun startEditing(key: Uuid, column: TableColumn<*, *>?) {
        stopEditing()
        entryBeforeEditing = items.firstOrNull { it.key == key }?.entry?.value
        editingRowWrapper.value = EditingRow(key, column)
    }

    /**
     * Edits the selected row, if any, putting the focus in its category's field. The row is scrolled into view and laid
     * out first, so its cells are there to show the fields and take the focus.
     */
    fun editSelectedRow() {
        val index = selectionModel.selectedIndex
        val key = selectionModel.selectedItem?.key ?: return
        scrollTo(index)
        layout()
        startEditing(key, categoryColumn)
    }

    /**
     * Stops editing the row being edited, if any, keeping its changes. A field of the row that has the focus gives it
     * to the table first, so leaving it is handled, such as checking its amount, while the field still shows its entry.
     */
    fun stopEditing() {
        if (editingRowWrapper.value == null) return
        if (isInEditingRow(scene?.focusOwner)) requestFocus()
        editingRowWrapper.value = null
        entryBeforeEditing = null
    }

    /**
     * Stops editing the row being edited, if any, putting back its category, memo and amount as they were when editing
     * started. They're put back before editing stops, so leaving the amount's field checks the amount put back.
     */
    fun cancelEditing() {
        val key = editingRowWrapper.value?.key ?: return
        val before = entryBeforeEditing
        val current = items.firstOrNull { it.key == key }?.entry?.value
        if (before != null && current != null) {
            if (current.categoryText != before.categoryText) onCategoryChange(key, before.categoryText)
            if (current.memo != before.memo) onMemoChange(key, before.memo)
            if (current.amountText != before.amountText) onAmountChange(key, before.amountText)
            // Putting back the amount's text doesn't put back its error, so an amount that was shown as an error is
            // checked again, as leaving its field does.
            if (before.isAmountError && !current.isAmountError) onAmountFocusLost(key)
        }
        stopEditing()
    }

    /** Whether [node] is in one of the editing row's cells. */
    private fun isInEditingRow(node: Node?): Boolean {
        val key = editingRowWrapper.value?.key ?: return false
        return generateSequence(node) { it.parent }.any { it is TransactionSplitFieldCell && it.key == key }
    }

    /**
     * Shows [entries], replacing the ones shown. While the rows are for the same entries in the same order, each row's
     * entry is updated in place, so a field the user is typing in keeps its focus. Otherwise the rows are replaced,
     * editing stops if the row being edited was removed, and the selection follows the entries by key, so a moved row
     * stays selected. A row added to rows already shown is selected and edited, with the focus in its category's field,
     * and removing the selected row selects the one that takes its place, or the new last row.
     */
    fun show(entries: List<TransactionEntryInput>) {
        val isSameRows = entries.size == items.size && entries.indices.all { entries[it].key == items[it].key }
        if (isSameRows) {
            // Leaves the rows whose entries are unchanged, so only the changed rows' cells update.
            entries.forEachIndexed { index, entry ->
                val row = items[index]
                if (row.entry.value != entry) row.entry.value = entry
            }
        } else {
            replaceRows(entries)
        }
    }

    /** Replaces the rows with [entries]' rows, as [show] describes. */
    private fun replaceRows(entries: List<TransactionEntryInput>) {
        val editingKey = editingRowWrapper.value?.key
        if (editingKey != null && entries.none { it.key == editingKey }) stopEditing()

        val selectedIndex = selectionModel.selectedIndex
        val selectedKey = selectionModel.selectedItem?.key
        val shownRows = items.associateBy { it.key }
        // Keeps the rows that are still shown, so a moved row is the same row.
        items.setAll(
            entries.map { entry ->
                shownRows[entry.key]?.apply { this.entry.value = entry } ?: TransactionSplitRow(entry)
            },
        )

        val addedIndex = if (shownRows.isEmpty()) -1 else entries.indexOfFirst { it.key !in shownRows }
        val newIndex = when {
            addedIndex >= 0 -> addedIndex
            selectedKey == null -> -1
            else -> entries.indexOfFirst { it.key == selectedKey }.takeIf { it >= 0 }
                ?: minOf(selectedIndex, entries.lastIndex)
        }
        if (newIndex >= 0) {
            selectionModel.clearAndSelect(newIndex)
            scrollTo(newIndex)
        } else {
            selectionModel.clearSelection()
        }

        // A row the user added, rather than the empty row put in place of the only one when it's removed, is edited
        // straight away, so they can fill it in.
        if (addedIndex >= 0 && entries.size > shownRows.size) editSelectedRow()
    }

    /** Lists [texts] in the category combo boxes, as the categories' and transfer accounts' text. */
    fun showCategories(texts: List<String>) {
        if (texts != categoryTexts) {
            categoryTexts.setAll(texts)
        }
    }

    // Each column's cells are given the row's whole entry and show the part of it they edit.
    private fun entryColumn(id: String, titleKey: String) =
        column<TransactionSplitRow, TransactionEntryInput>(id, titleKey) { it.entry }
}

/** A row of the split dialog's table, holding the entry with [key] as it changes. */
internal class TransactionSplitRow(entry: TransactionEntryInput) {
    val key: Uuid = entry.key
    val entry: ObjectProperty<TransactionEntryInput> = SimpleObjectProperty(entry)
}
