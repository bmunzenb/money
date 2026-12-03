package com.munzenberger.money.core.category

import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.category.CategoryId

/**
 * Validates a [CategoryInput] and, if it's valid, replaces the existing category with [CategoryId] in the repository
 * with it.
 */
class UpdateCategoryUseCase {
    suspend operator fun invoke(
        repository: MoneyRepository,
        categoryId: CategoryId,
        input: CategoryInput,
    ): SaveCategoryResult =
        repository.saveCategory(input, categoryId) { update(it) }
}
