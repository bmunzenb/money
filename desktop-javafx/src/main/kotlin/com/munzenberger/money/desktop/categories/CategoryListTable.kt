package com.munzenberger.money.desktop.categories

import com.munzenberger.money.core.category.CategoryGroup
import com.munzenberger.money.core.category.CategoryNode
import com.munzenberger.money.data.api.category.Category
import com.munzenberger.money.desktop.strings
import javafx.beans.property.ReadOnlyStringWrapper
import javafx.css.PseudoClass
import javafx.scene.control.ContextMenu
import javafx.scene.control.MenuItem
import javafx.scene.control.SeparatorMenuItem
import javafx.scene.control.TreeItem
import javafx.scene.control.TreeTableColumn
import javafx.scene.control.TreeTableRow
import javafx.scene.control.TreeTableView
import javafx.scene.input.MouseButton

/**
 * The category list's tree table. Each group is a top-level row, with its categories' trees beneath it, each category
 * with its subcategories beneath it, except the [CategoryGroup.All] group, whose top-level categories are the
 * top-level rows. Every row starts expanded. Double-clicking a category's row calls [onCategoryClick]; its context
 * menu calls [onCategoryClick] or [onCategorySettingsClick].
 */
class CategoryListTable(
    private val onCategoryClick: (Category) -> Unit,
    private val onCategorySettingsClick: (Category) -> Unit,
) : TreeTableView<CategoryListRow>() {

    private val nameColumn = column(
        id = "name",
        titleKey = "category_name_column_title",
        groupValue = { it.title() },
        categoryValue = { it.name },
    )

    private val typeColumn = column(
        id = "type",
        titleKey = "category_type_column_title",
        categoryValue = { it.type.value.label },
    )

    // The groups last shown, so showing the same groups again doesn't rebuild the rows, which would expand any rows the
    // user collapsed.
    private var shownGroups: List<CategoryGroup>? = null

    init {
        columnResizePolicy = CONSTRAINED_RESIZE_POLICY_LAST_COLUMN
        columns.setAll(nameColumn, typeColumn)
        // The top-level rows are under a root that isn't shown.
        root = TreeItem()
        isShowRoot = false
        setRowFactory { CategoryListTableRow() }
    }

    /** Shows [groups]' rows, unless they're already shown. */
    fun show(groups: List<CategoryGroup>) {
        if (groups == shownGroups) return
        shownGroups = groups
        root.children.setAll(
            groups.flatMap { group ->
                // The All group has every category, so its categories are the top-level rows, without a group row.
                when (group) {
                    is CategoryGroup.All -> group.categories.map { it.treeItem() }
                    is CategoryGroup.ByCategoryType -> listOf(group.treeItem())
                }
            }
        )
    }

    private fun CategoryGroup.treeItem(): TreeItem<CategoryListRow> =
        TreeItem<CategoryListRow>(CategoryListRow.GroupRow(this)).apply {
            isExpanded = true
            children.setAll(categories.map { it.treeItem() })
        }

    private fun CategoryNode.treeItem(): TreeItem<CategoryListRow> =
        TreeItem<CategoryListRow>(CategoryListRow.CategoryRow(category)).apply {
            isExpanded = true
            children.setAll(this@treeItem.children.map { it.treeItem() })
        }

    private fun column(
        id: String,
        titleKey: String,
        groupValue: (CategoryGroup) -> String = { "" },
        categoryValue: (Category) -> String = { "" },
    ) = TreeTableColumn<CategoryListRow, String>(strings.getString(titleKey)).apply {
        this.id = id
        setCellValueFactory { features ->
            val text = when (val row = features.value.value) {
                is CategoryListRow.GroupRow -> groupValue(row.group)
                is CategoryListRow.CategoryRow -> categoryValue(row.category)
                null -> ""
            }
            ReadOnlyStringWrapper(text)
        }
    }

    /**
     * Sets the group rows apart from their categories' rows, by the stylesheet's group pseudo class, and gives the
     * categories' rows a context menu. Opens a category on a double click.
     */
    private inner class CategoryListTableRow : TreeTableRow<CategoryListRow>() {
        // Opens or edits the category in the row. The row reuses it for whichever category it shows.
        private val categoryContextMenu = ContextMenu(
            MenuItem(strings.getString("category_menu_item_title")).apply {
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
            pseudoClassStateChanged(GROUP_PSEUDO_CLASS, !empty && item is CategoryListRow.GroupRow)
            contextMenu = if (!empty && item is CategoryListRow.CategoryRow) categoryContextMenu else null
        }
    }

    private companion object {
        val GROUP_PSEUDO_CLASS: PseudoClass = PseudoClass.getPseudoClass("group")
    }
}
