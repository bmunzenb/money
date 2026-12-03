package com.munzenberger.money.core.category

import com.munzenberger.money.core.asResult
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.category.Category
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * Returns a flow of the repository's categories, grouped by the latest [CategoryGrouping], each wrapped in a [Result]
 * (see [asResult]).
 *
 * A new grouping regroups the categories already read, without reading them from the repository again.
 *
 * The categories in each group are trees of [CategoryNode]s: the top-level categories are sorted by name, and each has
 * its child categories, sorted by name. A category whose parent isn't in its group is at the top level of the group,
 * and categories in a parent cycle follow the other trees, each cycle rooted at its first category by name. Category
 * type groups are in the order of their constants, and [CategoryGrouping.None] has a single group of all the
 * categories. Every grouping only has groups that have categories, so there are no groups when there are no
 * categories.
 */
class GetCategoryGroupsUseCase {
    operator fun invoke(
        repository: MoneyRepository,
        grouping: Flow<CategoryGrouping>,
    ): Flow<Result<List<CategoryGroup>>> =
        combine(repository.categories, grouping) { categories, grouping ->
            when (grouping) {
                CategoryGrouping.None ->
                    if (categories.isEmpty()) emptyList() else listOf(CategoryGroup.All(categories.toTrees()))
                CategoryGrouping.CategoryType -> groupByCategoryType(categories)
            }
        }.asResult()
}

private fun groupByCategoryType(categories: List<Category>): List<CategoryGroup> =
    categories.groupBy { it.type }
        .entries.sortedBy { it.key.value.ordinal }
        .map { (categoryType, categories) -> CategoryGroup.ByCategoryType(categoryType, categories.toTrees()) }
