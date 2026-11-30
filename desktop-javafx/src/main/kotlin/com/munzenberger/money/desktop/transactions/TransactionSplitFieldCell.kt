package com.munzenberger.money.desktop.transactions

import com.munzenberger.money.desktop.components.setError
import com.munzenberger.money.desktop.components.setTextIfChanged
import com.munzenberger.money.presentation.transactions.TransactionEntryInput
import javafx.scene.Node
import javafx.scene.control.ComboBox
import javafx.scene.control.ContentDisplay
import javafx.scene.control.Control
import javafx.scene.control.TableCell
import javafx.scene.control.TextInputControl
import javafx.scene.input.KeyCode
import javafx.scene.input.KeyEvent
import javafx.scene.input.MouseButton
import javafx.scene.input.MouseEvent
import kotlin.uuid.Uuid

/**
 * A cell of [table] showing part of the entry in its row as text, which the user edits in [field] while [table] is
 * editing the row. The text is typed in [editor]: the field itself, or a combo box's editor. The cell shows the entry's
 * [textOf], and each change the user makes to it is passed to [onTextChange] with the entry's key. Leaving the field is
 * passed to [onFocusLost], and the cell is shown as an error while [isError] is true of the entry.
 *
 * Clicking the cell while its row is already selected, or double-clicking it, edits its row with the focus in this
 * cell's field. Pressing Enter in the field stops editing, and Escape cancels it, putting the row back as it was,
 * unless they pick an item from, or close, a combo box's list.
 *
 * The table reuses a cell for another row as it scrolls or its rows are replaced. If that happens while the cell's
 * field has the focus, the user has in effect left the entry they were typing in, so that entry is passed to
 * [onFocusLost] before the cell shows the next one.
 */
internal class TransactionSplitFieldCell(
    private val table: TransactionSplitTable,
    private val field: Control,
    private val editor: TextInputControl,
    private val textOf: (TransactionEntryInput) -> String,
    private val onTextChange: (key: Uuid, text: String) -> Unit,
    private val onFocusLost: (key: Uuid) -> Unit = {},
    private val isError: (TransactionEntryInput) -> Boolean = { false },
) : TableCell<TransactionSplitRow, TransactionEntryInput>() {

    // Set while the cell fills in its row's text, so showing an entry, or another entry as the cell is reused, isn't
    // taken as the user changing it.
    private var isUpdating = false

    // Whether the cell's row was selected when the mouse was pressed on it, before the press selected it.
    private var wasRowSelected = false

    /** The key of the entry the cell shows, or null while it's empty. */
    val key: Uuid?
        get() = item?.key

    private val isRowEditing: Boolean
        get() = key != null && table.editingRow.value?.key == key

    init {
        field.maxWidth = Double.MAX_VALUE
        editor.textProperty().addListener { _, _, text ->
            if (!isUpdating) item?.let { onTextChange(it.key, text) }
        }
        field.focusedProperty().addListener { _, _, focused ->
            if (!focused) item?.let { onFocusLost(it.key) }
        }

        table.editingRow.addListener { _, _, editing ->
            render()
            if (editing != null && editing.key == key && editing.column == tableColumn) field.requestFocus()
        }

        // A filter, so it runs before the table selects the row on the same press.
        addEventFilter(MouseEvent.MOUSE_PRESSED) { event ->
            wasRowSelected = tableRow?.isSelected == true
            // A press on the editing row's cell around its field goes to the field, rather than to the table, which
            // would take the focus from the row and stop editing it.
            if (isRowEditing && (event.target as? Node)?.isInside(field) != true) {
                field.requestFocus()
                event.consume()
            }
        }
        addEventHandler(MouseEvent.MOUSE_CLICKED) { event ->
            if (event.button == MouseButton.PRIMARY && event.isStillSincePress && !isRowEditing) {
                val isClickOnSelectedRow = event.clickCount == 1 && wasRowSelected
                if (isClickOnSelectedRow || event.clickCount == 2) {
                    key?.let { table.startEditing(it, tableColumn) }
                }
            }
        }

        // A filter, so Enter stops editing, and Escape cancels it, before the field passes them on to the dialog's
        // default or cancel button. While a combo box's list is showing, Enter picks the highlighted item and Escape
        // closes the list instead.
        addEventFilter(KeyEvent.KEY_PRESSED) { event ->
            if (!isRowEditing || (field as? ComboBox<*>)?.isShowing == true) return@addEventFilter
            when (event.code) {
                KeyCode.ENTER -> table.stopEditing()
                KeyCode.ESCAPE -> table.cancelEditing()
                else -> return@addEventFilter
            }
            event.consume()
        }
    }

    override fun updateItem(item: TransactionEntryInput?, empty: Boolean) {
        val previousKey = this.item?.key
        if (field.isFocused && previousKey != null && previousKey != item?.key) onFocusLost(previousKey)

        super.updateItem(item, empty)
        render()
    }

    /** Shows the entry's text in the field while its row is being edited, or as the cell's text otherwise. */
    private fun render() {
        val entry = item
        val isError = entry != null && !isEmpty && isError(entry)
        setError(isError)
        field.setError(isError)
        when {
            isEmpty || entry == null -> {
                text = null
                graphic = null
            }
            isRowEditing -> {
                isUpdating = true
                try {
                    editor.setTextIfChanged(textOf(entry))
                } finally {
                    isUpdating = false
                }
                text = null
                graphic = field
                contentDisplay = ContentDisplay.GRAPHIC_ONLY
            }
            else -> {
                text = textOf(entry)
                graphic = null
                contentDisplay = ContentDisplay.TEXT_ONLY
            }
        }
    }
}

/** Whether this node is [ancestor] or inside it. */
internal fun Node.isInside(ancestor: Node): Boolean = generateSequence(this) { it.parent }.any { it === ancestor }
