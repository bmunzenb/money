package com.munzenberger.money.core.category

import com.munzenberger.money.data.api.category.Category

sealed interface SaveCategoryResult {
    data class Success(val category: Category) : SaveCategoryResult

    /** The input failed validation, so nothing was written. */
    data class Invalid(val errors: Set<CategoryInputError>) : SaveCategoryResult

    /** The input was valid, but the category couldn't be written. */
    data class Failure(val cause: Throwable) : SaveCategoryResult
}
