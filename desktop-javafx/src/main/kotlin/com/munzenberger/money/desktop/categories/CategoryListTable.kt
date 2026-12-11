package com.munzenberger.money.desktop.categories

import com.munzenberger.money.core.category.CategoryGroup
import com.munzenberger.money.data.api.category.Category
import com.munzenberger.money.desktop.components.column
import com.munzenberger.money.desktop.components.columnLayoutKey
import com.munzenberger.money.desktop.components.saveColumnLayout
import com.munzenberger.money.desktop.components.textColumn
import com.munzenberger.money.desktop.strings
import com.munzenberger.money.presentation.preferences.UserPreferences
import javafx.beans.property.ReadOnlyObjectWrapper
import javafx.collections.FXCollections
import javafx.css.PseudoClass
import javafx.scene.control.ContextMenu
import javafx.scene.control.MenuItem
import javafx.scene.control.SeparatorMenuItem
import javafx.scene.control.TableCell
import javafx.scene.control.TableRow
import javafx.scene.control.TableView
import javafx.scene.input.KeyCode
import javafx.scene.input.MouseButton
import javafx.util.Callback
import java.util.IdentityHashMap

/**
 * The category list's table. Each group's rows follow one another: the group's row, then its categories' rows, each
 * category followed by its subcategories' and shown by its full path. Opening a category, by a double click or Enter,
 * calls [onCategoryClick]; its row's context menu calls [onCategoryClick] or [onCategorySettingsClick].
 *
 * The columns stretch to fill the table's width. Resizing a column takes the space from the last column only, leaving
 * the others as they are. Their order and widths are saved in [preferences].
 */
class CategoryListTable(
    preferences: UserPreferences,
    private val onCategoryClick: (Category) -> Unit,
    private val onCategorySettingsClick: (Category) -> Unit,
) : TableView<CategoryListRow>() {

    // Shows each group's title and each category's path. Sorting by it orders the categories by their paths, name by
    // name, so each category's subcategories stay beneath it.
    private val pathColumn = column<CategoryListRow, CategoryListRow>(
        id = "path",
        titleKey = "category_name_column_title",
    ) { ReadOnlyObjectWrapper(it) }.apply {
        setCellFactory { CategoryPathCell() }
        comparator = Comparator { a, b ->
            if (a is CategoryListRow.CategoryRow && b is CategoryListRow.CategoryRow) {
                categoryPathOrder.compare(a, b)
            } else {
                a.sectionPosition().compareTo(b.sectionPosition())
            }
        }
    }

    private val typeColumn = textColumn<CategoryListRow>(id = "type", titleKey = "category_type_column_title") { row ->
        when (row) {
            is CategoryListRow.GroupRow -> ""
            is CategoryListRow.CategoryRow -> row.category.type.value.label
        }
    }

    // The groups last shown, so showing the same groups again doesn't rebuild the rows.
    private var shownGroups: List<CategoryGroup>? = null

    init {
        columnResizePolicy = CONSTRAINED_RESIZE_POLICY_LAST_COLUMN
        columns.setAll(pathColumn, typeColumn)
        setRowFactory { CategoryListTableRow() }
        // Opens the selected category on Enter, as a double click does.
        setOnKeyPressed { event ->
            if (event.code == KeyCode.ENTER) {
                (selectionModel.selectedItem as? CategoryListRow.CategoryRow)?.let {
                    onCategoryClick(it.category)
                    event.consume()
                }
            }
        }
        saveColumnLayout(preferences, COLUMN_LAYOUT_KEY)
        // Sorts the rows by the sorted columns, keeping each group's rows together. With no sorted columns, the rows
        // keep their order, as with the default sort policy.
        sortPolicy = Callback { table ->
            table.comparator?.let { comparator ->
                val sorted = table.items.sortedBySections(comparator)

                // Sorts the items in place, rather than replacing them, so the table keeps its selection, as with the
                // default sort policy.
                val positions = IdentityHashMap<CategoryListRow, Int>()
                sorted.forEachIndexed { index, row -> positions[row] = index }
                FXCollections.sort(table.items, compareBy { positions.getValue(it) })
            }
            true
        }
    }

    /** Shows [groups]' rows, sorted by the sorted columns, unless they're already shown. */
    fun show(groups: List<CategoryGroup>) {
        if (groups == shownGroups) return
        shownGroups = groups
        items.setAll(groups.flatMap { it.rows() })
        // The sort policy doesn't sort new rows by itself.
        sort()
    }

    // Shows a group's title, or a category's full path.
    private class CategoryPathCell : TableCell<CategoryListRow, CategoryListRow>() {
        override fun updateItem(item: CategoryListRow?, empty: Boolean) {
            super.updateItem(item, empty)
            text = when (item) {
                null -> null
                is CategoryListRow.GroupRow -> item.group.title()
                is CategoryListRow.CategoryRow -> categoryPathText(item.names)
            }
        }
    }

    // Marks the groups' rows so the stylesheet can set them apart from the categories' rows. Gives the categories' rows
    // a context menu and opens their category on a double click.
    private inner class CategoryListTableRow : TableRow<CategoryListRow>() {
        // Opens or edits the category in the row. The row reuses it for whichever category it shows.
        private val categoryContextMenu = ContextMenu(
            MenuItem(strings.getString("category_register_menu_item_title")).apply {
                styleClass += "default-menu-item"
                setOnAction {
                    (item as? CategoryListRow.CategoryRow)?.let { onCategoryClick(it.category) }
                }
            },
            SeparatorMenuItem(),
            MenuItem(strings.getString("category_settings_menu_item_title")).apply {
                setOnAction {
                    (item as? CategoryListRow.CategoryRow)?.let { onCategorySettingsClick(it.category) }
                }
            },
        )

        init {
            setOnMouseClicked { event ->
                if (event.button == MouseButton.PRIMARY && event.clickCount == 2) {
                    (item as? CategoryListRow.CategoryRow)?.let { onCategoryClick(it.category) }
                }
            }
        }

        override fun updateItem(item: CategoryListRow?, empty: Boolean) {
            super.updateItem(item, empty)
            pseudoClassStateChanged(GROUP_PSEUDO_CLASS, item is CategoryListRow.GroupRow)
            contextMenu = if (item is CategoryListRow.CategoryRow) categoryContextMenu else null
        }
    }

    private companion object {
        val COLUMN_LAYOUT_KEY = columnLayoutKey("category.list.columns")
        val GROUP_PSEUDO_CLASS: PseudoClass = PseudoClass.getPseudoClass("group")
    }
}
