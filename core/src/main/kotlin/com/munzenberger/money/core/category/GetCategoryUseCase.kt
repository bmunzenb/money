package com.munzenberger.money.core.category

import com.munzenberger.money.core.asResult
import com.munzenberger.money.core.requireFound
import com.munzenberger.money.data.api.EntityNotFoundException
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.category.Category
import com.munzenberger.money.data.api.category.CategoryId
import kotlinx.coroutines.flow.Flow

/**
 * Returns a flow of the repository's category with [CategoryId], wrapped in a [Result] (see [asResult]). It emits
 * again whenever the category changes.
 *
 * If there's no such category, such as after it's removed, it emits a failure with an [EntityNotFoundException] (see
 * [requireFound]).
 */
class GetCategoryUseCase {
    operator fun invoke(repository: MoneyRepository, categoryId: CategoryId): Flow<Result<Category>> =
        repository.categoryById(categoryId)
            .asResult()
            .requireFound { "No category with id ${categoryId.value}" }
}
