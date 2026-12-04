package com.munzenberger.money.desktop.components

import javafx.collections.FXCollections
import javafx.collections.ListChangeListener
import javafx.collections.ObservableList
import javafx.collections.WeakListChangeListener
import javafx.collections.transformation.FilteredList
import javafx.css.PseudoClass
import javafx.scene.control.ComboBox
import javafx.scene.control.ListView
import javafx.scene.control.TextFormatter
import javafx.scene.control.skin.ComboBoxListViewSkin
import javafx.scene.layout.Region

/**
 * An editable combo box whose list, as the user types, shows only the items that contain the typed text anywhere in
 * them, ignoring case. Typing shows the list, or hides it while no item matches or the text is empty. Showing the list
 * another way, such as clicking the arrow or pressing Alt+Down, shows all the items. Picking an item, by clicking it or
 * moving to it with the arrow keys, sets the text to it, as in any combo box, and the user can still type text that
 * isn't an item.
 *
 * Its items are set through [allItems], or kept in step with a list through [followItems], since [getItems] holds only
 * the ones that match. It uses the editor's text formatter, so the editor can't have another.
 */
class FilterComboBox : ComboBox<String>() {
    private val sourceItems: ObservableList<String> = FXCollections.observableArrayList()
    private val filteredItems = FilteredList(sourceItems)

    /**
     * The items the list can show, which it filters as the user types. Setting them while the user is typing, such as
     * when they finish loading, shows the items that match as typing does.
     */
    var allItems: List<String>
        get() = sourceItems
        set(value) {
            keepingText { sourceItems.setAll(value) }
            showMatchesAgain()
        }

    // Held by the combo box, since the list it follows holds it only weakly, so a combo box that's discarded, such as a
    // table cell's, can be collected.
    private var followedItemsListener: ListChangeListener<String>? = null

    /**
     * Whether the user can only read the text: the editor can't be edited and the list can't be shown, while the text
     * keeps its normal look, unlike a disabled combo box's. The arrow is dimmed through the `read-only` pseudo-class.
     */
    var isReadOnly: Boolean = false
        set(value) {
            field = value
            editor.isEditable = !value
            pseudoClassStateChanged(READ_ONLY_PSEUDO_CLASS, value)
            if (value) hide()
        }

    // The text the list is filtered by, empty while it shows all the items.
    private var filterText = ""

    // The editor's text after the last change the user made to it, rather than one set on it, such as by picking an
    // item or by the screen filling the field in. Only the user's changes filter the list.
    private var typedText: String? = null

    // While the items change, the combo box's selection follows them, which can change its value and so set the
    // editor's text to the value's. The editor turns those changes down, keeping the text the user typed.
    private var isKeepingText = false

    // While the list is shown again to fit the items that match, showing it keeps the filter.
    private var isShowingFiltered = false

    init {
        isEditable = true
        items = filteredItems
        editor.textFormatter = TextFormatter<String>(::filterChange)
        // Added before any listener the screen adds, so the list is filtered before the screen hears of the change.
        editor.textProperty().addListener { _, _, text -> onTextChange(text) }
    }

    /**
     * Shows [items] as [allItems], and again each time they change, as when several combo boxes, such as a table's
     * cells', list the same items. Like setting [allItems], a change keeps the text the user typed.
     */
    fun followItems(items: ObservableList<String>) {
        followedItemsListener = ListChangeListener<String> { allItems = items }.also {
            items.addListener(WeakListChangeListener(it))
        }
        allItems = items
    }

    // An editable combo box's skin gives its editor the focus, which shows the caret and the focused selection, only
    // when the combo box's focus changes. One focused before its skin exists, such as the split table's, shown in a
    // cell and focused straight away, would leave its editor without the focus, so its skin is created first. Applying
    // CSS creates the skin once the combo box is in a scene, and does nothing before then.
    override fun requestFocus() {
        if (skin == null) applyCss()
        super.requestFocus()
    }

    // Covers every way of showing the list, such as clicking the arrow or pressing Alt+Down. Showing it again after
    // filtering keeps the filter, and any other way shows all the items.
    override fun show() {
        if (isShowing || isReadOnly) return
        if (!isShowingFiltered) {
            filter("")
            // The screens fill the field in by setting the editor's text, which leaves the value as it was, so the item
            // the text names is made the value, highlighting it in the list, and Down moves on from it.
            keepingText { value = editor.text.takeIf { it in sourceItems } }
        }
        unpinListSize()
        super.show()
    }

    private fun filterChange(change: TextFormatter.Change): TextFormatter.Change? {
        if (isKeepingText) return null
        typedText = if (change.isSetText) null else change.controlNewText
        return change
    }

    private fun onTextChange(text: String) {
        val isTyped = text == typedText
        typedText = null
        when {
            text.isEmpty() -> {
                hide()
                filter("")
            }
            isTyped -> {
                filter(text)
                if (filteredItems.isEmpty()) hide() else showFiltered()
            }
        }
    }

    private fun filter(text: String) {
        if (text == filterText) return
        filterText = text
        keepingText {
            filteredItems.setPredicate(if (text.isEmpty()) null else { item -> item.contains(text, ignoreCase = true) })
        }
    }

    /**
     * Runs [block], which changes the items, keeping the editor's text as it is. The value is then the item the text
     * names, selected in the list, or null, rather than another item the selection moved to, so picking any item sets
     * the text.
     *
     * The list focuses its first row as its items change, and pressing Down while it's shown moves on from the focused
     * row, which would skip the first match. The list's focus is put back on the selected item, or none.
     */
    private fun keepingText(block: () -> Unit) {
        isKeepingText = true
        try {
            block()
            if (value != null && value != editor.text) value = null
            if (value != null) selectionModel.select(value)
            popupList?.focusModel?.focus(selectionModel.selectedIndex)
        } finally {
            isKeepingText = false
        }
    }

    // The list the skin shows in the popup, once the skin exists.
    private val popupList: ListView<*>?
        get() = (skin as? ComboBoxListViewSkin<*>)?.popupContent as? ListView<*>

    // After the items change, the list is shown as typing would show it: hidden while nothing matches, and otherwise
    // shown again to fit the items. One that typing hid for having no matches is shown once some do, while the user
    // is still in the field and its text is still what they typed.
    private fun showMatchesAgain() {
        val isStillTyping = filterText.isNotEmpty() && filterText == editor.text && isFocused
        when {
            filteredItems.isEmpty() -> hide()
            isShowing || isStillTyping -> showFiltered()
        }
    }

    // The skin sizes the list only as it's shown. It's hidden and shown again, keeping the filter, so it fits the items
    // that match, even when there are fewer of them.
    private fun showFiltered() {
        isShowingFiltered = true
        try {
            hide()
            show()
        } finally {
            isShowingFiltered = false
        }
    }

    // As the skin shows the list, it fixes the list's size to what it was or to its preferred size, whichever is
    // bigger, so a list that was shown with more items would keep their height. Its size is computed again before it's
    // shown.
    private fun unpinListSize() {
        val list = popupList ?: return
        list.setMinSize(Region.USE_COMPUTED_SIZE, Region.USE_COMPUTED_SIZE)
        list.setPrefSize(Region.USE_COMPUTED_SIZE, Region.USE_COMPUTED_SIZE)
    }

    private companion object {
        val READ_ONLY_PSEUDO_CLASS: PseudoClass = PseudoClass.getPseudoClass("read-only")

        // Text set on the editor replaces all of it, leaving the caret at the start. The user's changes don't, other
        // than deleting all the text, which is handled the same either way.
        val TextFormatter.Change.isSetText: Boolean
            get() = rangeStart == 0 && rangeEnd == controlText.length && caretPosition == 0 && anchor == 0
    }
}
