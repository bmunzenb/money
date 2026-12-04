package com.munzenberger.money.core.category

import com.munzenberger.money.core.asResult
import com.munzenberger.money.core.requireFound
import com.munzenberger.money.data.api.EntityNotFoundException
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.category.CategoryId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Returns a flow of the path to the repository's category with [CategoryId], wrapped in a [Result] (see [asResult]).
 *
 * The path's ancestors are looked up among all the categories, as [GetCategoriesUseCase] does, so it emits again
 * whenever any category changes, such as when an ancestor is renamed or the category moves to another parent. A
 * category whose parent isn't in the repository has no ancestors, and a category in a parent cycle has the ancestors
 * of its cycle's tree.
 *
 * If there's no such category, such as after it's removed, it emits a failure with an [EntityNotFoundException] (see
 * [requireFound]).
 */
class GetCategoryPathUseCase {
    operator fun invoke(repository: MoneyRepository, categoryId: CategoryId): Flow<Result<CategoryPath>> =
        repository.categories
            .map { categories -> categories.toPaths().firstOrNull { it.category.id == categoryId } }
            .asResult()
            .requireFound { "No category with id ${categoryId.value}" }
}
