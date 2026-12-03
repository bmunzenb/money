package com.munzenberger.money.presentation.categories

import com.munzenberger.money.data.api.category.Category
import com.munzenberger.money.data.api.category.CategoryTypeConstant
import com.munzenberger.money.presentation.state.LoadState

/** The category form, for adding a new category or editing an existing one. */
data class CategorySettingsUiState(
    /**
     * The category being edited, as it was when the form was filled in from it, or null when adding a new
     * category. The fields can't be shown until it's loaded.
     */
    val existingCategory: LoadState<Category>? = null,
    /** The text in the category's name field. A category must have a name. */
    val name: String = "",
    /** Whether the category is for income or expenses. A new category starts as an expense. */
    val type: CategoryTypeConstant = CategoryTypeConstant.Expense,
    /**
     * The categories that can be this category's parent: those without a parent of their own, other than the category
     * being edited, sorted by name.
     */
    val parentCategories: LoadState<List<Category>> = LoadState.Loading,
    /** The text in the parent category field: a parent category's name, or blank for a top-level category. */
    val parentName: String = "",
    /** The parent category matching [parentName], or null if the name is blank or matches none. */
    val parent: Category? = null,
) {
    val isEditing: Boolean
        get() = existingCategory != null

    /** Whether the fields can be shown: always for a new category, or once the category being edited is loaded. */
    val isFormReady: Boolean
        get() = existingCategory == null || existingCategory is LoadState.Loaded
}
