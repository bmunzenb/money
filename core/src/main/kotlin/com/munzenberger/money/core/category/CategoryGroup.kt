package com.munzenberger.money.core.category

import com.munzenberger.money.data.api.category.CategoryType

/**
 * Categories that share a value of a [CategoryGrouping], as paths in tree order: each category is followed by its
 * descendants in the group, and the categories at each level are sorted by name. Each path has the category's ancestors
 * among all the categories, whichever groups they're in.
 */
sealed interface CategoryGroup {
    val categories: List<CategoryPath>

    data class All(override val categories: List<CategoryPath>) : CategoryGroup

    data class ByCategoryType(
        val categoryType: CategoryType,
        override val categories: List<CategoryPath>,
    ) : CategoryGroup
}
