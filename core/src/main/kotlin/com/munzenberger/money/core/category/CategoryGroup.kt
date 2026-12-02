package com.munzenberger.money.core.category

import com.munzenberger.money.data.api.category.CategoryType

/** Categories that share a value of a [CategoryGrouping], as trees whose top-level categories are sorted by name. */
sealed interface CategoryGroup {
    val categories: List<CategoryNode>

    data class All(override val categories: List<CategoryNode>) : CategoryGroup

    data class ByCategoryType(
        val categoryType: CategoryType,
        override val categories: List<CategoryNode>,
    ) : CategoryGroup
}
