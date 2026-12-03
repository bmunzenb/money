package com.munzenberger.money.presentation.categories

import com.munzenberger.money.core.category.CategoryPath
import com.munzenberger.money.data.api.category.Category
import com.munzenberger.money.data.api.category.CategoryType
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
    /** The category types to choose from, in the order of their constants. */
    val categoryTypes: LoadState<List<CategoryType>> = LoadState.Loading,
    /**
     * Whether the category is for income or expenses, or null until one is known. A new category starts as an
     * expense once the category types load.
     */
    val type: CategoryType? = null,
    /**
     * The categories that can be this category's parent: all but the category being edited and its subcategories, in
     * the order [com.munzenberger.money.core.category.GetCategoriesUseCase] reads them.
     */
    val parentCategories: LoadState<List<CategoryPath>> = LoadState.Loading,
    /** The text in the parent category field: a parent category's path, or blank for a top-level category. */
    val parentName: String = "",
    /** The parent category whose path is shown as [parentName], or null if the text is blank or matches none. */
    val parent: CategoryPath? = null,
    /** The text in the category's comments field, which may span several lines. */
    val memo: String = "",
) {
    val isEditing: Boolean
        get() = existingCategory != null

    /** Whether the fields can be shown: always for a new category, or once the category being edited is loaded. */
    val isFormReady: Boolean
        get() = existingCategory == null || existingCategory is LoadState.Loaded
}
