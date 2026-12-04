package com.munzenberger.money.core.category

import com.munzenberger.money.core.asResult
import com.munzenberger.money.data.api.MoneyRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * Returns a flow of the repository's categories, grouped by the latest [CategoryGrouping], each wrapped in a [Result]
 * (see [asResult]).
 *
 * A new grouping regroups the categories already read, without reading them from the repository again.
 *
 * The categories in each group are [CategoryPath]s in tree order: each category is followed by its descendants in the
 * group, and the categories at each level are sorted by name. Each category's ancestors are looked up among all the
 * categories before they're grouped, so a category keeps its full path even when its parent is in another group. A
 * category whose parent isn't in the repository has no ancestors, and categories in a parent cycle follow the others,
 * each cycle rooted at its first category by name. Category type groups are in the order of their constants, and
 * [CategoryGrouping.None] has a single group of all the categories. Every grouping only has groups that have
 * categories, so there are no groups when there are no categories.
 */
class GetCategoryGroupsUseCase {
    operator fun invoke(
        repository: MoneyRepository,
        grouping: Flow<CategoryGrouping>,
    ): Flow<Result<List<CategoryGroup>>> =
        combine(repository.categories, grouping) { categories, grouping ->
            val paths = categories.toPaths()
            when (grouping) {
                CategoryGrouping.None -> if (paths.isEmpty()) emptyList() else listOf(CategoryGroup.All(paths))
                CategoryGrouping.CategoryType -> groupByCategoryType(paths)
            }
        }.asResult()
}

// Grouping the paths keeps their tree order within each group.
private fun groupByCategoryType(paths: List<CategoryPath>): List<CategoryGroup> =
    paths.groupBy { it.category.type }
        .entries.sortedBy { it.key.value.ordinal }
        .map { (categoryType, paths) -> CategoryGroup.ByCategoryType(categoryType, paths) }
