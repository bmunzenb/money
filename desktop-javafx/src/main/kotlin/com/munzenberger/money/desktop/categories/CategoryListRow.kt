package com.munzenberger.money.desktop.categories

import com.munzenberger.money.core.category.CategoryGroup
import com.munzenberger.money.core.category.CategoryNode
import com.munzenberger.money.data.api.category.Category
import com.munzenberger.money.data.api.category.CategoryTypeConstant

/** A row of the category list's table: a group, then a row for each of its categories. */
sealed interface CategoryListRow {
    data class GroupRow(val group: CategoryGroup) : CategoryListRow

    /** A category, with the [names] of its path from its top-level category down to the category itself. */
    data class CategoryRow(val category: Category, val names: List<String>) : CategoryListRow
}

/**
 * A group's rows: its group row, then its categories' rows, each category followed by its subcategories'. The all
 * categories group has only its categories' rows.
 */
internal fun CategoryGroup.rows(): List<CategoryListRow> {
    val categoryRows = categories.flatMap { it.rows(ancestorNames = emptyList()) }
    return if (this is CategoryGroup.All) categoryRows else listOf(CategoryListRow.GroupRow(this)) + categoryRows
}

// The node's row, then its children's rows, each with the names of its path.
private fun CategoryNode.rows(ancestorNames: List<String>): List<CategoryListRow> {
    val names = ancestorNames + category.name
    return listOf(CategoryListRow.CategoryRow(category, names)) + children.flatMap { it.rows(names) }
}

/**
 * Orders category rows by their paths, ignoring case, comparing name by name, so each category's subcategories follow
 * it, before the next category at its level.
 */
internal val categoryPathOrder = Comparator<CategoryListRow.CategoryRow> { a, b ->
    a.names.zip(b.names)
        .map { (nameA, nameB) -> nameA.lowercase().compareTo(nameB.lowercase()) }
        .firstOrNull { it != 0 }
        ?: a.names.size.compareTo(b.names.size)
}

/**
 * These rows sorted by [comparator]: the categories in each group, keeping each group's row first. Category type groups
 * stay in the order of their constants.
 */
internal fun List<CategoryListRow>.sortedBySections(comparator: Comparator<CategoryListRow>): List<CategoryListRow> {
    val sections = sections()
    // The all categories group is the only section when it's shown, so only category type groups need ordering.
    val sectionOrder: Comparator<List<CategoryListRow>> = compareBy(nullsLast()) { it.first().categoryType() }
    val rowOrder = compareBy<CategoryListRow> { it.sectionPosition() }.then(comparator)
    return sections.sortedWith(sectionOrder).flatMap { it.sortedWith(rowOrder) }
}

/**
 * Splits the rows into their groups' sections: each group's row, then its categories' rows. The all categories group
 * has no group row, so its section is just its categories' rows.
 */
internal fun List<CategoryListRow>.sections(): List<List<CategoryListRow>> {
    val sections = mutableListOf<MutableList<CategoryListRow>>()
    forEach { row ->
        if (row is CategoryListRow.GroupRow || sections.isEmpty()) {
            sections += mutableListOf<CategoryListRow>()
        }
        sections.last() += row
    }
    return sections
}

/** Where the row goes in its group's section: the group's row first, then its categories' rows. */
internal fun CategoryListRow.sectionPosition(): Int = when (this) {
    is CategoryListRow.GroupRow -> 0
    is CategoryListRow.CategoryRow -> 1
}

// The category type of a category type group's row, or null for any other row.
private fun CategoryListRow.categoryType(): CategoryTypeConstant? =
    ((this as? CategoryListRow.GroupRow)?.group as? CategoryGroup.ByCategoryType)?.categoryType?.value
