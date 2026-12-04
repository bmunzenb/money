package com.munzenberger.money.presentation.categories

import com.munzenberger.money.core.category.CategoryPath
import com.munzenberger.money.data.api.register.CategoryRegisterEntry
import com.munzenberger.money.presentation.state.LoadState

/**
 * The state of a category's details. [category] is the path to the route's category, or an error if it can't be read
 * or there's no category with the route's id, such as after it's removed. [register] is the category's register
 * entries, or an error if they can't be read. [includeSubcategories] is whether the category's register includes the
 * entries in its subcategories.
 */
data class CategoryDetailsUiState(
    val category: LoadState<CategoryPath> = LoadState.Loading,
    val register: LoadState<List<CategoryRegisterEntry>> = LoadState.Loading,
    val includeSubcategories: Boolean = true,
) {
    /** Whether the category's settings can be opened: once the category is loaded, so there's a category to edit. */
    val canOpenCategorySettings: Boolean
        get() = category is LoadState.Loaded
}
