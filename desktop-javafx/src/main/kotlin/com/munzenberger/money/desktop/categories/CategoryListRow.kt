package com.munzenberger.money.desktop.categories

import com.munzenberger.money.core.category.CategoryGroup
import com.munzenberger.money.data.api.category.Category

/** A row of the category list's tree: a group, or a category within it. */
sealed interface CategoryListRow {
    data class GroupRow(val group: CategoryGroup) : CategoryListRow

    data class CategoryRow(val category: Category) : CategoryListRow
}
