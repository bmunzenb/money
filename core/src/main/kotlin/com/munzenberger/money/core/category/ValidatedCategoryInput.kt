package com.munzenberger.money.core.category

import com.munzenberger.money.data.api.category.Category
import com.munzenberger.money.data.api.category.CategoryId

/** A [CategoryInput] that's been validated: either the category to write, or why it can't be written. */
internal sealed interface ValidatedCategoryInput {
    data class Valid(val category: Category) : ValidatedCategoryInput

    data class Invalid(val errors: Set<CategoryInputError>) : ValidatedCategoryInput
}

/**
 * Validates this input and, if it's valid, turns it into the category with [categoryId]: values are trimmed, and
 * blank optional values are left out. A blank [CategoryInput.parentName] makes it a top-level category; otherwise it
 * must name an existing [CategoryInput.parent].
 */
internal fun CategoryInput.validate(categoryId: CategoryId): ValidatedCategoryInput {
    val errors = buildSet {
        if (name.isBlank()) add(CategoryInputError.BlankName)
        if (categoryType == null) add(CategoryInputError.MissingCategoryType)
        if (parentName.isNotBlank() && parent == null) add(CategoryInputError.UnknownParent)
    }
    if (errors.isNotEmpty() || categoryType == null) {
        return ValidatedCategoryInput.Invalid(errors)
    }

    val category = Category(
        id = categoryId,
        name = name.trim(),
        parentId = parent?.takeIf { parentName.isNotBlank() }?.id,
        type = categoryType,
        memo = memo.trim().ifEmpty { null },
    )

    return ValidatedCategoryInput.Valid(category)
}
