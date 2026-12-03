package com.munzenberger.money.core.category

import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.category.CategoryId

/** Validates a [CategoryInput] and, if it's valid, adds it to the repository as a new category. */
class CreateCategoryUseCase {
    suspend operator fun invoke(repository: MoneyRepository, input: CategoryInput): SaveCategoryResult =
        repository.saveCategory(input, CategoryId()) { add(it) }
}
