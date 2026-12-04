package com.munzenberger.money.core.category

import com.munzenberger.money.core.asResult
import com.munzenberger.money.data.api.MoneyRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Returns a flow of the repository's categories, each with its ancestors, wrapped in a [Result] (see [asResult]).
 *
 * The categories are in tree order: each category is followed by its child categories, and the categories at each
 * level are sorted by name. The ancestors are looked up among the categories read, so the categories are read once. A
 * category whose parent isn't in the repository is at the top level, with no ancestors, as is the first category by
 * name in a parent cycle, whose other categories follow it as its descendants.
 */
class GetCategoriesUseCase {
    operator fun invoke(repository: MoneyRepository): Flow<Result<List<CategoryPath>>> =
        repository.categories.map { it.toPaths() }.asResult()
}
